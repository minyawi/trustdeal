package com.trustdeal.ingest;

import com.trustdeal.domain.Merchant;
import com.trustdeal.domain.Offer;
import com.trustdeal.domain.PricePoint;
import com.trustdeal.domain.Product;
import com.trustdeal.repo.MerchantRepository;
import com.trustdeal.repo.OfferRepository;
import com.trustdeal.repo.PricePointRepository;
import com.trustdeal.repo.ProductRepository;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Normalise, déduplique et persiste les offres brutes.
 *
 * Règles clés :
 * - identité produit = GTIN/EAN ;
 * - identité offre = (produit, domaine marchand) ;
 * - un seul relevé de prix par (produit, marchand, jour) ;
 * - une offre invalide est ignorée et comptée, jamais injectée en base.
 *
 * Les offres sont traitées par lots dans des transactions séparées : un import
 * de plusieurs dizaines de milliers de lignes reste rapide et borné en mémoire.
 */
@Service
public class OfferIngestionService {

    private static final int CHUNK_SIZE = 500;

    private static final Set<String> AFFILIATE_HOSTS = Set.of(
            "awin1.com", "www.awin1.com", "awin.com", "www.awin.com",
            "productdata.awin.com", "productserve.com", "www.productserve.com"
    );

    private final ProductRepository productRepository;
    private final MerchantRepository merchantRepository;
    private final OfferRepository offerRepository;
    private final PricePointRepository pricePointRepository;
    private final EntityManager entityManager;
    private final TransactionTemplate transactionTemplate;

    public OfferIngestionService(ProductRepository productRepository,
                                 MerchantRepository merchantRepository,
                                 OfferRepository offerRepository,
                                 PricePointRepository pricePointRepository,
                                 EntityManager entityManager,
                                 PlatformTransactionManager transactionManager) {
        this.productRepository = productRepository;
        this.merchantRepository = merchantRepository;
        this.offerRepository = offerRepository;
        this.pricePointRepository = pricePointRepository;
        this.entityManager = entityManager;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public IngestionStats ingest(List<RawOffer> rawOffers, String sourceId) {
        List<RawOffer> valid = new ArrayList<>(rawOffers.size());
        int skipped = 0;
        for (RawOffer raw : rawOffers) {
            if (isValid(raw)) {
                valid.add(raw);
            } else {
                skipped++;
            }
        }

        int created = 0;
        int updated = 0;
        for (int start = 0; start < valid.size(); start += CHUNK_SIZE) {
            List<RawOffer> chunk = valid.subList(start, Math.min(valid.size(), start + CHUNK_SIZE));
            IngestionStats stats = transactionTemplate.execute(status -> ingestChunk(chunk, sourceId));
            if (stats != null) {
                created += stats.created();
                updated += stats.updated();
            }
        }

        return new IngestionStats(rawOffers.size(), created, updated, skipped);
    }

    private IngestionStats ingestChunk(List<RawOffer> chunk, String sourceId) {
        Map<String, RawOffer> sampleByGtin = new LinkedHashMap<>();
        Map<String, RawOffer> sampleByDomain = new LinkedHashMap<>();
        Set<String> gtins = new HashSet<>();
        Map<String, String> names = new HashMap<>();
        for (RawOffer raw : chunk) {
            String gtin = raw.gtin().trim();
            gtins.add(gtin);
            sampleByGtin.putIfAbsent(gtin, raw);
            String domain = domainFor(raw);
            sampleByDomain.putIfAbsent(domain, raw);
            names.put(domain, merchantNameFor(raw, domain));
        }

        Map<String, Product> products = new HashMap<>();
        for (Product product : productRepository.findByGtinIn(gtins)) {
            products.put(product.getGtin(), product);
        }

        Map<String, Merchant> merchants = new HashMap<>();
        for (Merchant merchant : merchantRepository.findByDomainIn(sampleByDomain.keySet())) {
            merchants.put(merchant.getDomain(), merchant);
            // Un marchand déjà connu et confirmé par un flux Awin devient vérifié.
            if (isAwinSource(sourceId)) {
                merchant.setVerified(true);
            }
        }

        for (String gtin : gtins) {
            if (products.containsKey(gtin)) {
                continue;
            }
            RawOffer sample = sampleByGtin.get(gtin);
            Product product = new Product();
            product.setGtin(gtin);
            product.setTitle(sample.title().trim());
            product.setBrand(hasText(sample.brand()) ? sample.brand().trim() : "Inconnu");
            product.setCategory(hasText(sample.category()) ? sample.category().trim() : "Divers");
            product.setDescription(sample.description());
            entityManager.persist(product);
            products.put(gtin, product);
        }

        for (Map.Entry<String, String> entry : names.entrySet()) {
            String domain = entry.getKey();
            if (merchants.containsKey(domain)) {
                continue;
            }
            RawOffer sample = sampleByDomain.get(domain);
            RawMerchant rawMerchant = sample.merchant();
            Merchant merchant = new Merchant();
            merchant.setName(truncate(entry.getValue(), 255));
            merchant.setDomain(truncate(domain, 255));
            merchant.setLegalName(rawMerchant == null ? null : truncate(rawMerchant.legalName(), 255));
            merchant.setSiren(rawMerchant == null ? null : truncate(rawMerchant.siren(), 255));
            merchant.setCountry((rawMerchant != null && hasText(rawMerchant.country()))
                    ? truncate(rawMerchant.country().trim(), 255) : "FR");
            merchant.setDomainCreatedAt(rawMerchant == null ? null : rawMerchant.domainCreatedAt());
            merchant.setRating((rawMerchant == null || rawMerchant.rating() == null) ? 0.0 : rawMerchant.rating());
            merchant.setReviewCount((rawMerchant == null || rawMerchant.reviewCount() == null) ? 0 : rawMerchant.reviewCount());
            merchant.setAcceptsCard(rawMerchant != null && Boolean.TRUE.equals(rawMerchant.acceptsCard()));
            merchant.setAcceptsPaypal(rawMerchant != null && Boolean.TRUE.equals(rawMerchant.acceptsPaypal()));
            merchant.setWireOnly(rawMerchant != null && Boolean.TRUE.equals(rawMerchant.wireOnly()));
            merchant.setReturnDays((rawMerchant == null || rawMerchant.returnDays() == null) ? 0 : rawMerchant.returnDays());
            merchant.setHasCgv(rawMerchant != null && Boolean.TRUE.equals(rawMerchant.hasCgv()));
            merchant.setHasContactPage(rawMerchant != null && Boolean.TRUE.equals(rawMerchant.hasContactPage()));
            merchant.setIncidents((rawMerchant == null || rawMerchant.incidents() == null) ? 0 : rawMerchant.incidents());
            merchant.setVerified(isAwinSource(sourceId));
            merchant.setDescription(
                    "Vendeur découvert via la source " + sourceId + ". Données à vérifier.");
            entityManager.persist(merchant);
            merchants.put(domain, merchant);
        }

        // Flush pour disposer des identifiants générés avant de créer les offres.
        entityManager.flush();

        List<Long> productIds = products.values().stream().map(Product::getId).distinct().toList();
        List<Long> merchantIds = merchants.values().stream().map(Merchant::getId).distinct().toList();

        Map<String, Offer> offers = new LinkedHashMap<>();
        for (Offer offer : offerRepository.findByProductIdInAndMerchantIdIn(productIds, merchantIds)) {
            offers.put(offerKey(offer.getProduct().getId(), offer.getMerchant().getId()), offer);
        }

        LocalDate today = LocalDate.now();
        Set<String> pricePointKeys = new HashSet<>();
        for (PricePoint point : pricePointRepository.findByDateAndProductIdInAndMerchantIdIn(today, productIds, merchantIds)) {
            pricePointKeys.add(offerKey(point.getProduct().getId(), point.getMerchant().getId()));
        }

        int created = 0;
        int updated = 0;
        for (RawOffer raw : chunk) {
            Product product = products.get(raw.gtin().trim());
            Merchant merchant = merchants.get(domainFor(raw));
            if (product == null || merchant == null) {
                continue;
            }

            String key = offerKey(product.getId(), merchant.getId());
            Offer offer = offers.get(key);
            boolean isNew = offer == null;
            if (isNew) {
                offer = new Offer();
                offer.setProduct(product);
                offer.setMerchant(merchant);
                // Une nouvelle offre n'est pas mise en avant avant la curation :
                // évite d'exposer un flot d'offres pendant l'ingestion.
                offer.setFeatured(false);
                offers.put(key, offer);
                entityManager.persist(offer);
                created++;
            } else {
                updated++;
            }

            BigDecimal safePrice = raw.price() == null ? BigDecimal.ZERO : raw.price();
            offer.setPrice(safePrice.setScale(2, RoundingMode.HALF_UP));
            offer.setListPrice(raw.listPrice() == null
                    ? null
                    : raw.listPrice().setScale(2, RoundingMode.HALF_UP));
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
            if (hasText(raw.hotLevel())) {
                offer.setHotLevel(raw.hotLevel().trim().toUpperCase(Locale.ROOT));
            }
            offer.setSeenAt(LocalDateTime.now());

            if (pricePointKeys.add(key)) {
                PricePoint point = new PricePoint();
                point.setProduct(product);
                point.setMerchant(merchant);
                point.setDate(today);
                point.setPrice(safePrice.setScale(2, RoundingMode.HALF_UP));
                entityManager.persist(point);
            }
        }

        return new IngestionStats(chunk.size(), created, updated, 0);
    }

    private String offerKey(Long productId, Long merchantId) {
        return productId + ":" + merchantId;
    }

    private boolean isAwinSource(String sourceId) {
        return sourceId != null && sourceId.toLowerCase(Locale.ROOT).contains("awin");
    }

    private String domainFor(RawOffer raw) {
        RawMerchant merchant = raw.merchant();
        String rawDomain = merchant != null && hasText(merchant.domain()) ? merchant.domain() : null;

        if (hasText(rawDomain)) {
            return normalizeDomain(rawDomain);
        }

        String urlHost = domainFromUrl(raw.url());
        if (urlHost != null && !AFFILIATE_HOSTS.contains(urlHost)) {
            return urlHost;
        }

        if (merchant != null && hasText(merchant.name())) {
            return slug(merchant.name());
        }
        return urlHost == null ? "unknown.example" : urlHost;
    }

    private String merchantNameFor(RawOffer raw, String domain) {
        RawMerchant merchant = raw.merchant();
        if (merchant != null && hasText(merchant.name())) {
            return merchant.name().trim();
        }
        return domain;
    }

    private String slug(String value) {
        String slug = value.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
        return slug.isBlank() ? "marchand-inconnu.merchant" : slug + ".merchant";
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
            host = host.toLowerCase(Locale.ROOT);
            if (host.startsWith("www.")) host = host.substring(4);
            return host;
        } catch (Exception e) {
            return null;
        }
    }

    private String normalizeDomain(String value) {
        String domain = value.trim().toLowerCase(Locale.ROOT);
        domain = domain.replaceFirst("^https?://", "");
        int slash = domain.indexOf('/');
        if (slash >= 0) {
            domain = domain.substring(0, slash);
        }
        int colon = domain.indexOf(':');
        if (colon >= 0) {
            domain = domain.substring(0, colon);
        }
        if (domain.startsWith("www.")) {
            domain = domain.substring(4);
        }
        return domain.isBlank() ? "unknown.example" : domain;
    }

    private String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
