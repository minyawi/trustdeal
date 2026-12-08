package com.trustdeal.ingest;

import com.trustdeal.domain.Merchant;
import com.trustdeal.domain.Offer;
import com.trustdeal.domain.PricePoint;
import com.trustdeal.domain.Product;
import com.trustdeal.repo.MerchantRepository;
import com.trustdeal.repo.OfferRepository;
import com.trustdeal.repo.PricePointRepository;
import com.trustdeal.repo.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Normalise, déduplique et persiste les offres brutes.
 *
 * Règles clés :
 * - identité produit = GTIN/EAN ;
 * - identité offre = (produit, domaine marchand) ;
 * - un seul relevé de prix par (produit, marchand, jour) ;
 * - une offre invalide est ignorée et comptée, jamais injectée en base.
 */
@Service
public class OfferIngestionService {

    private final ProductRepository productRepository;
    private final MerchantRepository merchantRepository;
    private final OfferRepository offerRepository;
    private final PricePointRepository pricePointRepository;

    public OfferIngestionService(ProductRepository productRepository,
                                 MerchantRepository merchantRepository,
                                 OfferRepository offerRepository,
                                 PricePointRepository pricePointRepository) {
        this.productRepository = productRepository;
        this.merchantRepository = merchantRepository;
        this.offerRepository = offerRepository;
        this.pricePointRepository = pricePointRepository;
    }

    @Transactional
    public IngestionStats ingest(List<RawOffer> rawOffers, String sourceId) {
        int created = 0;
        int updated = 0;
        int skipped = 0;

        for (RawOffer raw : rawOffers) {
            if (!isValid(raw)) {
                skipped++;
                continue;
            }

            Product product = upsertProduct(raw);
            Merchant merchant = upsertMerchant(raw.merchant(), raw.url(), sourceId);
            boolean isNew = upsertOffer(raw, product, merchant);
            recordPricePoint(raw, product, merchant);

            if (isNew) {
                created++;
            } else {
                updated++;
            }
        }

        return new IngestionStats(rawOffers.size(), created, updated, skipped);
    }

    private boolean isValid(RawOffer raw) {
        if (raw == null) return false;
        String domain = raw.merchant() == null ? null : raw.merchant().domain();
        if (!hasText(domain)) domain = domainFromUrl(raw.url());
        boolean hasBasic = hasText(raw.gtin())
                && hasText(raw.title())
                && hasText(domain)
                && hasText(raw.url())
                && (raw.url().startsWith("http://") || raw.url().startsWith("https://"));
        if (!hasBasic) return false;
        // Prix produit normal (>0) OU promo/voucher (prix absent/0 mais code promo présent)
        if (raw.price() != null && raw.price().compareTo(BigDecimal.ZERO) > 0) return true;
        return hasText(raw.couponCode()) || "promo".equalsIgnoreCase(raw.category());
    }

    private String domainFromUrl(String url) {
        if (url == null || url.isBlank()) return null;
        try {
            java.net.URI uri = java.net.URI.create(url.trim());
            String host = uri.getHost();
            if (host == null) return null;
            host = host.toLowerCase(java.util.Locale.ROOT);
            if (host.startsWith("www.")) host = host.substring(4);
            return host;
        } catch (Exception e) {
            return null;
        }
    }

    private Product upsertProduct(RawOffer raw) {
        String gtin = raw.gtin().trim();
        return productRepository.findByGtin(gtin).orElseGet(() -> {
            Product product = new Product();
            product.setGtin(gtin);
            product.setTitle(raw.title().trim());
            product.setBrand(hasText(raw.brand()) ? raw.brand().trim() : "Inconnu");
            product.setCategory(hasText(raw.category()) ? raw.category().trim() : "Divers");
            product.setDescription(raw.description());
            return productRepository.save(product);
        });
    }

    private Merchant upsertMerchant(RawMerchant raw, String offerUrl, String sourceId) {
        String rawDomain = (raw != null && hasText(raw.domain())) ? raw.domain() : domainFromUrl(offerUrl);
        if (!hasText(rawDomain) && raw != null && hasText(raw.name())) {
            rawDomain = raw.name().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "") + ".merchant";
        }
        String domain = normalizeDomain(rawDomain == null ? "unknown.example" : rawDomain);
        String merchantName = (raw != null && hasText(raw.name())) ? raw.name().trim() : domain;
        return merchantRepository.findByDomain(domain).orElseGet(() -> {
            Merchant merchant = new Merchant();
            merchant.setName(merchantName);
            merchant.setDomain(domain);
            merchant.setLegalName(raw == null ? null : raw.legalName());
            merchant.setSiren(raw == null ? null : raw.siren());
            merchant.setCountry((raw != null && hasText(raw.country())) ? raw.country().trim() : "FR");
            merchant.setDomainCreatedAt(raw == null ? null : raw.domainCreatedAt());
            merchant.setRating((raw == null || raw.rating() == null) ? 0.0 : raw.rating());
            merchant.setReviewCount((raw == null || raw.reviewCount() == null) ? 0 : raw.reviewCount());
            merchant.setAcceptsCard(raw != null && Boolean.TRUE.equals(raw.acceptsCard()));
            merchant.setAcceptsPaypal(raw != null && Boolean.TRUE.equals(raw.acceptsPaypal()));
            merchant.setWireOnly(raw != null && Boolean.TRUE.equals(raw.wireOnly()));
            merchant.setReturnDays((raw == null || raw.returnDays() == null) ? 0 : raw.returnDays());
            merchant.setHasCgv(raw != null && Boolean.TRUE.equals(raw.hasCgv()));
            merchant.setHasContactPage(raw != null && Boolean.TRUE.equals(raw.hasContactPage()));
            merchant.setIncidents((raw == null || raw.incidents() == null) ? 0 : raw.incidents());
            merchant.setDescription(
                    "Vendeur découvert via la source " + sourceId + ". Données à vérifier.");
            return merchantRepository.save(merchant);
        });
    }

    private boolean upsertOffer(RawOffer raw, Product product, Merchant merchant) {
        Optional<Offer> existing = offerRepository
                .findFirstByProductIdAndMerchantId(product.getId(), merchant.getId());
        boolean created = existing.isEmpty();

        Offer offer = existing.orElseGet(Offer::new);
        offer.setProduct(product);
        offer.setMerchant(merchant);
        BigDecimal safePrice = raw.price() == null ? BigDecimal.ZERO : raw.price();
        offer.setPrice(safePrice.setScale(2, RoundingMode.HALF_UP));
        offer.setShipping(raw.shipping() == null
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : raw.shipping().setScale(2, RoundingMode.HALF_UP));
        offer.setCurrency(hasText(raw.currency()) ? raw.currency().trim().toUpperCase(Locale.ROOT) : "EUR");
        offer.setUrl(raw.url().trim());
        offer.setInStock(raw.inStock() == null || raw.inStock());
        offer.setCouponCode(hasText(raw.couponCode()) ? raw.couponCode().trim() : null);
        if (hasText(raw.imageUrl())) {
            offer.setImageUrl(raw.imageUrl().trim());
        }
        if (!created && offer.getImageUrl() == null && hasText(raw.imageUrl())) {
            offer.setImageUrl(raw.imageUrl().trim());
        }
        offer.setSeenAt(LocalDateTime.now());

        offerRepository.save(offer);
        return created;
    }

    private void recordPricePoint(RawOffer raw, Product product, Merchant merchant) {
        LocalDate today = LocalDate.now();
        PricePoint point = pricePointRepository
                .findFirstByProductIdAndMerchantIdAndDate(product.getId(), merchant.getId(), today)
                .orElseGet(PricePoint::new);

        point.setProduct(product);
        point.setMerchant(merchant);
        point.setDate(today);
        BigDecimal safePrice = raw.price() == null ? BigDecimal.ZERO : raw.price();
        point.setPrice(safePrice.setScale(2, RoundingMode.HALF_UP));
        pricePointRepository.save(point);
    }

    private String normalizeDomain(String value) {
        String domain = value.trim().toLowerCase(Locale.ROOT);
        domain = domain.replaceFirst("^https?://", "");
        int slash = domain.indexOf('/');
        if (slash >= 0) {
            domain = domain.substring(0, slash);
        }
        return domain;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
