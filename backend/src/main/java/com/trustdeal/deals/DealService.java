package com.trustdeal.deals;

import com.trustdeal.ai.AiAdvisor;
import com.trustdeal.api.PageResponse;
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
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class DealService {

    private final OfferRepository offerRepository;
    private final PricePointRepository pricePointRepository;
    private final UserInterestRepository interestRepository;
    private final TrustEngine trustEngine;
    private final AiAdvisor aiAdvisor;

    public DealService(OfferRepository offerRepository,
                       PricePointRepository pricePointRepository,
                       UserInterestRepository interestRepository,
                       TrustEngine trustEngine,
                       AiAdvisor aiAdvisor) {
        this.offerRepository = offerRepository;
        this.pricePointRepository = pricePointRepository;
        this.interestRepository = interestRepository;
        this.trustEngine = trustEngine;
        this.aiAdvisor = aiAdvisor;
    }

    @Cacheable(cacheNames = "deals", key = "T(java.util.Objects).hash(#category, #maxPrice, #minTrust, #q, #featuredOnly, #page, #size)")
    public PageResponse<DealDto> findDeals(String category, BigDecimal maxPrice, Double minTrust, String q, Boolean featuredOnly, int page, int size) {
        List<UserInterest> interests = interestRepository.findByUserIdAndActiveTrue("demo");
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);

        List<Offer> candidates = Boolean.TRUE.equals(featuredOnly)
                ? offerRepository.findByFeaturedTrue()
                : offerRepository.findAll();
        List<DealDto> all = candidates.stream()
                .map(o -> toDeal(o, interests))
                .filter(d -> {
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
        DealDto deal = toDeal(offer, interests);
        TrustScoreDto trust = trustEngine.compute(offer.getMerchant());

        List<PricePointDto> history = pricePointRepository
                .findByProductIdOrderByDateAsc(offer.getProduct().getId())
                .stream()
                .map(p -> new PricePointDto(p.getDate(), p.getPrice()))
                .toList();

        return new DealDetailDto(deal, history, trust);
    }

    public List<DealDto> recommend(String query, BigDecimal maxPrice) {
        String category = detectCategory(query);
        return findDeals(category, maxPrice, 0.0, null, false, 0, 20).items();
    }

    private DealDto toDeal(Offer offer, List<UserInterest> interests) {
        TrustScoreDto trust = trustEngine.compute(offer.getMerchant());
        BigDecimal price = offer.getPrice() == null ? BigDecimal.ZERO : offer.getPrice();
        boolean voucherDeal = price.compareTo(BigDecimal.ZERO) <= 0 && offer.getCouponCode() != null;
        BigDecimal reference = voucherDeal ? null : referencePrice(offer.getProduct(), price);

        double discountPct = 0;
        if (!voucherDeal && reference != null && reference.compareTo(BigDecimal.ZERO) > 0 && price.compareTo(BigDecimal.ZERO) > 0) {
            discountPct = reference.subtract(price)
                    .divide(reference, 4, RoundingMode.HALF_UP)
                    .doubleValue() * 100;
            discountPct = Math.max(0, Math.min(100, discountPct));
        }

        double interestMatch = interestMatch(offer.getProduct(), interests);
        boolean suspicious = !voucherDeal && ((trust.score() < 55 && discountPct > 35)
                || (offer.getMerchant().isWireOnly() && discountPct > 25)
                || offer.getMerchant().isBlacklisted());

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
                offer.getMerchant().getName(),
                offer.getPrice(),
                totalPrice,
                reference,
                discountPct,
                trust,
                suspicious,
                flags
        );

        return new DealDto(
                offer.getId(),
                offer.getProduct().getTitle(),
                offer.getProduct().getBrand(),
                offer.getProduct().getCategory(),
                offer.getMerchant().getName(),
                offer.getMerchant().getDomain(),
                offer.getPrice(),
                offer.getShipping(),
                totalPrice,
                reference,
                Math.round(discountPct * 10) / 10.0,
                trust.score(),
                trust.level(),
                dealScore,
                explanation,
                offer.getUrl(),
                offer.getCouponCode(),
                suspicious,
                flags,
                offer.getImageUrl(),
                offer.isFeatured()
        );
    }

    private BigDecimal referencePrice(Product product, BigDecimal fallback) {
        List<PricePoint> points = pricePointRepository
                .findByProductIdAndDateAfter(product.getId(), LocalDate.now().minusDays(90));

        if (points.isEmpty()) {
            return fallback;
        }

        List<BigDecimal> prices = points.stream()
                .map(PricePoint::getPrice)
                .sorted()
                .toList();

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
}
