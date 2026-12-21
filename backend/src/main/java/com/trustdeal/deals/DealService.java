package com.trustdeal.deals;

import com.trustdeal.ai.AiAdvisor;
import com.trustdeal.api.PageResponse;
import com.trustdeal.domain.Merchant;
import com.trustdeal.domain.Offer;
import com.trustdeal.domain.PricePoint;
import com.trustdeal.domain.Product;
import com.trustdeal.domain.UserInterest;
import com.trustdeal.repo.OfferRepository;
import com.trustdeal.repo.PricePointRepository;
import com.trustdeal.repo.UserInterestRepository;
import com.trustdeal.trust.TrustEngine;
import com.trustdeal.trust.TrustScoreDto;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
public class DealService {

    /** Remise minimale pour qualifier une promo « prix barré ». */
    private static final double LIST_PRICE_MIN_DISCOUNT = 3.0;
    /** Baisse minimale face au prix habituel du même vendeur pour qualifier une promo. */
    private static final double HISTORY_MIN_DISCOUNT = 5.0;

    private final OfferRepository offerRepository;
    private final PricePointRepository pricePointRepository;
    private final UserInterestRepository interestRepository;
    private final TrustEngine trustEngine;
    private final AiAdvisor aiAdvisor;
    private final DealCommunityService communityService;

    public DealService(OfferRepository offerRepository,
                       PricePointRepository pricePointRepository,
                       UserInterestRepository interestRepository,
                       TrustEngine trustEngine,
                       AiAdvisor aiAdvisor,
                       DealCommunityService communityService) {
        this.offerRepository = offerRepository;
        this.pricePointRepository = pricePointRepository;
        this.interestRepository = interestRepository;
        this.trustEngine = trustEngine;
        this.aiAdvisor = aiAdvisor;
        this.communityService = communityService;
    }

    @Cacheable(cacheNames = "deals", key = "T(java.util.Objects).hash(#category, #maxPrice, #minTrust, #q, #featuredOnly, #promoOnly, #country, #interestId, #page, #size)")
    public PageResponse<DealDto> findDeals(String category, BigDecimal maxPrice, Double minTrust, String q,
                                           Boolean featuredOnly, Boolean promoOnly, String country,
                                           Long interestId, int page, int size) {
        List<UserInterest> interests = interestRepository.findByUserIdAndActiveTrue("demo");
        UserInterest selectedInterest = null;
        if (interestId != null) {
            selectedInterest = interests.stream().filter(i -> interestId.equals(i.getId())).findFirst().orElse(null);
        }
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);

        List<Offer> candidates = Boolean.TRUE.equals(featuredOnly)
                ? offerRepository.findByFeaturedTrue()
                : offerRepository.findAll();

        // Détecter une baisse de prix demande une requête d'historique par offre.
        // On ne le fait que sur un ensemble raisonnable (offres mises en avant).
        boolean allowHistory = candidates.size() <= 1000;

        final UserInterest selected = selectedInterest;
        List<DealDto> all = candidates.stream()
                .map(o -> toDeal(o, interests, allowHistory))
                .filter(d -> {
                    // Par défaut on n'affiche que des offres sûres avec lien vérifié.
                    if (!d.urlVerified() || d.suspicious() || "ÉLEVÉ".equals(d.trustLevel())) {
                        return false;
                    }
                    if (Boolean.TRUE.equals(promoOnly) && !d.promo()) {
                        return false;
                    }
                    if (country != null && !country.isBlank() && !"ALL".equalsIgnoreCase(country)
                            && !normCountry(country).equals(normCountry(d.country()))) {
                        return false;
                    }
                    if (category != null && !category.isBlank()
                            && (d.category() == null || !d.category().equalsIgnoreCase(category))) {
                        return false;
                    }
                    if (maxPrice != null && d.totalPrice().compareTo(maxPrice) > 0) {
                        return false;
                    }
                    if (minTrust != null && d.trustScore() < minTrust) {
                        return false;
                    }
                    if (q != null && !q.isBlank()) {
                        String haystack = (d.title() + " " + d.brand() + " " + d.merchantName()).toLowerCase();
                        if (!haystack.contains(q.toLowerCase())) {
                            return false;
                        }
                    }
                    if (selected != null && !matchesInterest(d, selected)) {
                        return false;
                    }
                    return true;
                })
                .sorted(Comparator.comparingDouble(DealDto::dealScore).reversed())
                .toList();

        long total = all.size();
        int from = Math.min(safePage * safeSize, all.size());
        int to = Math.min(from + safeSize, all.size());
        List<DealDto> items = all.subList(from, to);
        return PageResponse.of(items, safePage, safeSize, total);
    }

    @Cacheable(cacheNames = "dealDetail", key = "#offerId")
    public DealDetailDto getDeal(Long offerId) {
        Offer offer = offerRepository.findById(offerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Offre introuvable"));

        List<UserInterest> interests = interestRepository.findByUserIdAndActiveTrue("demo");
        DealDto deal = toDeal(offer, interests, true);
        TrustScoreDto trust = trustEngine.compute(offer.getMerchant());

        List<PricePointDto> history = pricePointRepository
                .findByProductIdOrderByDateAsc(offer.getProduct().getId())
                .stream()
                .map(p -> new PricePointDto(p.getDate(), p.getPrice()))
                .toList();

        DealSocialDto social = communityService.getSocial(offerId, "demo");
        List<DealCommentDto> comments = communityService.getComments(offerId);
        return new DealDetailDto(deal, history, trust, social, comments);
    }

    public List<DealDto> recommend(String query, BigDecimal maxPrice) {
        String category = detectCategory(query);
        return findDeals(category, maxPrice, 0.0, null, false, false, "FR", null, 0, 20).items();
    }

    private DealDto toDeal(Offer offer, List<UserInterest> interests, boolean allowHistory) {
        Merchant merchant = offer.getMerchant();
        TrustScoreDto trust = trustEngine.compute(merchant);
        BigDecimal price = offer.getPrice() == null ? BigDecimal.ZERO : offer.getPrice();
        boolean voucherDeal = price.compareTo(BigDecimal.ZERO) <= 0 && StringUtils.hasText(offer.getCouponCode());

        PromoInfo promoInfo = promoFor(offer, price, voucherDeal, allowHistory);
        BigDecimal reference = promoInfo.reference() != null ? promoInfo.reference() : price;
        double discountPct = promoInfo.discountPct();

        double interestMatch = interestMatch(offer.getProduct(), interests);
        boolean suspicious = !voucherDeal && ((trust.score() < 55 && discountPct > 35)
                || (merchant.isWireOnly() && discountPct > 25)
                || merchant.isBlacklisted());

        double rawScore = voucherDeal
                ? (0.55 * (trust.score() / 100.0) + 0.45 * interestMatch)
                : 0.45 * Math.min(discountPct / 50.0, 1.0)
                  + 0.35 * (trust.score() / 100.0)
                  + 0.20 * interestMatch;
        if (suspicious) {
            rawScore *= 0.30;
        }
        double dealScore = Math.round(Math.min(1.0, rawScore) * 1000) / 10.0;

        List<String> flags = new ArrayList<>(trust.flags());
        if (!voucherDeal && discountPct > 60) {
            flags.add("Prix anormalement bas");
        }
        if (suspicious && !flags.contains("Offre à risque")) {
            flags.add("Offre à risque");
        }
        if (voucherDeal) {
            flags.add("Code promo (prix produit non fourni)");
        }

        BigDecimal totalPrice = price.add(
                offer.getShipping() == null ? BigDecimal.ZERO : offer.getShipping());

        String explanation = aiAdvisor.explain(
                offer.getProduct(),
                merchant.getName(),
                offer.getPrice(),
                totalPrice,
                reference,
                discountPct,
                promoInfo.type(),
                trust,
                suspicious,
                flags
        );

        return new DealDto(
                offer.getId(),
                offer.getProduct().getTitle(),
                offer.getProduct().getBrand(),
                offer.getProduct().getCategory(),
                merchant.getName(),
                merchant.getDomain(),
                normCountry(merchant.getCountry()),
                offer.getPrice(),
                offer.getListPrice(),
                offer.getShipping(),
                totalPrice,
                reference,
                Math.round(discountPct * 10) / 10.0,
                promoInfo.promo(),
                promoInfo.type(),
                trust.score(),
                trust.level(),
                dealScore,
                explanation,
                offer.getUrl(),
                offer.getCouponCode(),
                suspicious,
                flags,
                offer.getImageUrl(),
                offer.isFeatured(),
                offer.getHotLevel(),
                offer.isUrlVerified()
        );
    }

    /**
     * Détermine si une offre est une vraie promotion :
     * - prix barré (list_price) supérieur d'au moins 3 % au prix courant ;
     * - baisse d'au moins 5 % face au prix habituel du même vendeur ;
     * - code promo explicite.
     *
     * Un prix simplement compétitif face au marché n'est pas une promotion.
     */
    private PromoInfo promoFor(Offer offer, BigDecimal price, boolean voucherDeal, boolean allowHistory) {
        if (voucherDeal) {
            return new PromoInfo(true, "CODE_PROMO", null, 0);
        }

        double listDiscount = discountPct(offer.getListPrice(), price);
        if (listDiscount >= LIST_PRICE_MIN_DISCOUNT) {
            return new PromoInfo(true, "PRIX_BARRE", offer.getListPrice(), listDiscount);
        }

        if (allowHistory) {
            BigDecimal historyReference = historicalMedian(offer);
            double historyDiscount = discountPct(historyReference, price);
            if (historyDiscount >= HISTORY_MIN_DISCOUNT) {
                return new PromoInfo(true, "BAISSE_PRIX", historyReference, historyDiscount);
            }
        }

        if (StringUtils.hasText(offer.getCouponCode())) {
            return new PromoInfo(true, "CODE_PROMO", null, 0);
        }

        return new PromoInfo(false, null, null, 0);
    }

    private double discountPct(BigDecimal reference, BigDecimal price) {
        if (reference == null || price == null
                || reference.compareTo(BigDecimal.ZERO) <= 0
                || price.compareTo(BigDecimal.ZERO) <= 0
                || reference.compareTo(price) <= 0) {
            return 0;
        }
        return reference.subtract(price)
                .divide(reference, 4, RoundingMode.HALF_UP)
                .doubleValue() * 100;
    }

    /**
     * Médiane des prix du même produit chez le même vendeur sur 30 jours,
     * en excluant le relevé du jour (qui est le prix à évaluer).
     */
    private BigDecimal historicalMedian(Offer offer) {
        if (offer.getMerchant() == null || offer.getProduct() == null) {
            return null;
        }
        List<PricePoint> points = pricePointRepository
                .findByProductIdAndMerchantIdAndDateAfter(
                        offer.getProduct().getId(),
                        offer.getMerchant().getId(),
                        LocalDate.now().minusDays(30));
        if (points == null) {
            return null;
        }
        List<BigDecimal> prices = points.stream()
                .filter(p -> p.getDate() != null && p.getDate().isBefore(LocalDate.now()))
                .map(PricePoint::getPrice)
                .sorted()
                .toList();
        if (prices.size() < 2) {
            return null;
        }
        int middle = prices.size() / 2;
        if (prices.size() % 2 == 0) {
            return prices.get(middle - 1)
                    .add(prices.get(middle))
                    .divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
        }
        return prices.get(middle);
    }

    private double interestMatch(Product product, List<UserInterest> interests) {
        String haystack = ((product.getTitle() == null ? "" : product.getTitle()) + " "
                + (product.getDescription() == null ? "" : product.getDescription())).toLowerCase();
        for (UserInterest interest : interests) {
            if ("CATEGORY".equalsIgnoreCase(interest.getType())
                    && product.getCategory() != null
                    && product.getCategory().equalsIgnoreCase(interest.getValue())) {
                return 1.0;
            }
            if ("BRAND".equalsIgnoreCase(interest.getType())
                    && product.getBrand() != null
                    && product.getBrand().equalsIgnoreCase(interest.getValue())) {
                return 1.0;
            }
            if ("KEYWORD".equalsIgnoreCase(interest.getType())
                    && haystack.contains(interest.getValue().toLowerCase())) {
                return 1.0;
            }
        }
        return 0.25;
    }

    /** Normalise un pays (FR, France, fr-FR…) en code lisible à deux lettres. */
    static String normCountry(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String v = value.trim().toUpperCase(Locale.ROOT).replace('_', ' ');
        if (v.equals("FRANCE") || v.equals("FRENCH") || v.startsWith("FR")) return "FR";
        if (v.equals("UNITED KINGDOM") || v.equals("UK") || v.startsWith("GB")) return "GB";
        if (v.equals("GERMANY") || v.equals("ALLEMAGNE") || v.equals("GERMAN") || v.startsWith("DE")) return "DE";
        if (v.equals("UNITED STATES") || v.equals("USA") || v.startsWith("US")) return "US";
        if (v.equals("BELGIUM") || v.equals("BELGIQUE") || v.startsWith("BE")) return "BE";
        if (v.equals("SPAIN") || v.equals("ESPAGNE") || v.startsWith("ES")) return "ES";
        if (v.equals("ITALY") || v.equals("ITALIE") || v.startsWith("IT")) return "IT";
        return v;
    }

    private String detectCategory(String query) {
        if (query == null) {
            return null;
        }
        String q = query.toLowerCase();
        if (q.contains("high-tech") || q.contains("tech") || q.contains("casque")
                || q.contains("pc") || q.contains("tv") || q.contains("ordinateur")) {
            return "High-Tech";
        }
        if (q.contains("gaming") || q.contains("console") || q.contains("jeu")) {
            return "Gaming";
        }
        if (q.contains("maison") || q.contains("café") || q.contains("aspirateur")
                || q.contains("chaise")) {
            return "Maison";
        }
        if (q.contains("livre") || q.contains("lecture")) {
            return "Livres";
        }
        if (q.contains("sport") || q.contains("vélo") || q.contains("yoga")) {
            return "Sport";
        }
        return null;
    }

    private record PromoInfo(boolean promo, String type, BigDecimal reference, double discountPct) {
    }

    private boolean matchesInterest(DealDto d, UserInterest i) {
        if (i == null) return true;
        if (i.getMaxPrice() != null && d.totalPrice().compareTo(i.getMaxPrice()) > 0) return false;
        String value = i.getValue() == null ? "" : i.getValue().trim().toLowerCase(Locale.ROOT);
        if (value.isBlank()) return true;
        return switch (i.getType()) {
            case "CATEGORY" -> d.category() != null && d.category().equalsIgnoreCase(i.getValue());
            case "BRAND" -> d.brand() != null && d.brand().toLowerCase(Locale.ROOT).contains(value);
            case "KEYWORD" -> {
                String hay = ((d.title() == null ? "" : d.title()) + " " + (d.brand() == null ? "" : d.brand()) + " " + (d.category() == null ? "" : d.category())).toLowerCase(Locale.ROOT);
                yield hay.contains(value);
            }
            default -> true;
        };
    }
}
