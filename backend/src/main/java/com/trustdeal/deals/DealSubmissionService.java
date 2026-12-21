package com.trustdeal.deals;

import com.trustdeal.domain.Merchant;
import com.trustdeal.domain.Offer;
import com.trustdeal.domain.PricePoint;
import com.trustdeal.domain.Product;
import com.trustdeal.repo.MerchantRepository;
import com.trustdeal.repo.OfferRepository;
import com.trustdeal.repo.PricePointRepository;
import com.trustdeal.repo.ProductRepository;
import com.trustdeal.trust.CompanyVerificationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;

@Service
public class DealSubmissionService {

    private final OfferRepository offerRepository;
    private final MerchantRepository merchantRepository;
    private final ProductRepository productRepository;
    private final PricePointRepository pricePointRepository;
    private final CompanyVerificationService verificationService;

    public DealSubmissionService(OfferRepository offerRepository,
                                 MerchantRepository merchantRepository,
                                 ProductRepository productRepository,
                                 PricePointRepository pricePointRepository,
                                 CompanyVerificationService verificationService) {
        this.offerRepository = offerRepository;
        this.merchantRepository = merchantRepository;
        this.productRepository = productRepository;
        this.pricePointRepository = pricePointRepository;
        this.verificationService = verificationService;
    }

    @Transactional
    public DealSubmissionResult submit(DealSubmissionRequest req, String userId) {
        String url = clean(req.url());
        String title = clean(req.title());
        BigDecimal price = req.price();
        BigDecimal listPrice = req.listPrice();
        String merchantName = clean(req.merchantName());
        String category = clean(req.category());

        if (title == null || title.length() < 5) return DealSubmissionResult.rejected("Titre trop court.");
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) return DealSubmissionResult.rejected("Prix invalide.");
        if (url == null || !isHttpUrl(url)) return DealSubmissionResult.rejected("URL invalide (http/https requis).");
        String host = hostOf(url);
        if (host == null || host.isBlank()) return DealSubmissionResult.rejected("Domaine marchand introuvable.");

        // doublon URL
        boolean exists = offerRepository.findAll().stream().anyMatch(o -> url.equalsIgnoreCase(o.getUrl()));
        if (exists) return DealSubmissionResult.rejected("Cette offre existe déjà.");

        // validation "super deal"
        if (listPrice == null || listPrice.compareTo(price) <= 0) {
            return DealSubmissionResult.rejected("Ajoute un prix barré (ancien prix) supérieur au prix actuel pour valider la promo.");
        }
        BigDecimal discount = listPrice.subtract(price).multiply(new BigDecimal("100"))
                .divide(listPrice, 2, RoundingMode.HALF_UP);
        if (discount.compareTo(new BigDecimal("20")) < 0) {
            return DealSubmissionResult.rejected("Remise insuffisante (" + discount + "%). Seuls les vrais bons deals (>= 20%) sont acceptés.");
        }

        String domain = normalizeDomain(host);
        Merchant merchant = merchantRepository.findByDomain(domain)
                .orElseGet(() -> {
                    Merchant m = new Merchant();
                    m.setName(merchantName != null ? merchantName : domain);
                    m.setDomain(domain);
                    m.setCountry("FR");
                    m.setRating(4.0);
                    m.setReviewCount(0);
                    m.setVerified(false);
                    m.setAcceptsCard(true);
                    m.setAcceptsPaypal(false);
                    m.setWireOnly(false);
                    m.setReturnDays(14);
                    m.setHasCgv(true);
                    m.setHasContactPage(true);
                    m.setIncidents(0);
                    m.setDescription("Marchand ajouté par la communauté.");
                    try {
                        CompanyVerificationService.CompanyMatch match = verificationService.findBestMatch(m.getName(), m.getDomain());
                        if (match != null) {
                            m.setLegalName(match.legalName());
                            m.setSiren(match.siren());
                            m.setVerified(true);
                            m.setDescription("Entreprise vérifiée via Annuaire des Entreprises.");
                        }
                    } catch (Exception ignored) {}
                    return merchantRepository.save(m);
                });

        Product product = new Product();
        product.setTitle(title.length() > 255 ? title.substring(0, 255) : title);
        product.setBrand("Inconnu");
        product.setCategory((category == null || category.isBlank()) ? "Divers" : category);
        product.setDescription("Offre ajoutée par la communauté" + (userId != null ? " (" + userId + ")" : "") + ".");
        product = productRepository.save(product);

        Offer offer = new Offer();
        offer.setProduct(product);
        offer.setMerchant(merchant);
        offer.setPrice(price);
        offer.setListPrice(listPrice);
        offer.setShipping(BigDecimal.ZERO);
        offer.setCurrency("EUR");
        offer.setUrl(url);
        offer.setInStock(true);
        offer.setImageUrl(clean(req.imageUrl()));
        offer.setFeatured(true);
        offer.setHotLevel(discount.compareTo(new BigDecimal("40")) >= 0 ? "SUPER_HOT" : "HOT");
        offer.setSeenAt(LocalDateTime.now());
        offer = offerRepository.save(offer);

        PricePoint pp = new PricePoint();
        pp.setProduct(product);
        pp.setMerchant(merchant);
        pp.setDate(LocalDate.now());
        pp.setPrice(price);
        pricePointRepository.save(pp);

        return DealSubmissionResult.accepted(offer.getId(), discount.doubleValue(), "Deal accepté: remise vérifiée " + discount + "%.");
    }

    private boolean isHttpUrl(String url) {
        try {
            URI u = URI.create(url);
            String s = u.getScheme();
            return ("http".equalsIgnoreCase(s) || "https".equalsIgnoreCase(s)) && u.getHost() != null;
        } catch (Exception e) { return false; }
    }

    private String hostOf(String url) {
        try { return URI.create(url).getHost(); } catch (Exception e) { return null; }
    }

    private String normalizeDomain(String host) {
        String h = host.toLowerCase(Locale.ROOT).trim();
        if (h.startsWith("www.")) h = h.substring(4);
        return h;
    }

    private String clean(String s) {
        if (s == null) return null;
        String v = s.trim();
        return v.isEmpty() ? null : v;
    }
}
