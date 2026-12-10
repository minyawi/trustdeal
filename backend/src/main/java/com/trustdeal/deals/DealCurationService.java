package com.trustdeal.deals;

import com.trustdeal.domain.Offer;
import com.trustdeal.repo.OfferRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class DealCurationService {

    private final OfferRepository offerRepository;

    public DealCurationService(OfferRepository offerRepository) {
        this.offerRepository = offerRepository;
    }

    /**
     * Sélectionne les meilleures offres par marchand.
     * - dédoublonne par code promo (même marchand + même code)
     * - garde top 5 par marchand (max 2 par catégorie)
     * - marque featured=true/false
     */
    @Transactional
    public int curate() {
        List<Offer> offers = offerRepository.findAll();
        if (offers.isEmpty()) return 0;
        offerRepository.resetFeatured();

        Map<Long, List<Offer>> byMerchant = offers.stream()
                .filter(o -> o.getMerchant() != null && o.getMerchant().getId() != null)
                .collect(Collectors.groupingBy(o -> o.getMerchant().getId()));

        Set<Long> featuredIds = new HashSet<>();

        for (List<Offer> merchantOffers : byMerchant.values()) {
            // dedupe par code promo
            Map<String, Offer> deduped = new LinkedHashMap<>();
            for (Offer o : merchantOffers) {
                String key = dedupeKey(o);
                Offer existing = deduped.get(key);
                if (existing == null || score(o) > score(existing)) {
                    deduped.put(key, o);
                }
            }

            List<Offer> ranked = deduped.values().stream()
                    .sorted(Comparator.comparingDouble(this::score).reversed()
                            .thenComparing(Offer::getSeenAt, Comparator.nullsLast(Comparator.reverseOrder())))
                    .toList();

            Map<String, Integer> perCategory = new HashMap<>();
            int kept = 0;
            for (Offer o : ranked) {
                if (kept >= 5) break; // max 5 par marchand (simple et sûr)
                String cat = o.getProduct() != null && o.getProduct().getCategory() != null
                        ? o.getProduct().getCategory().toLowerCase(Locale.ROOT) : "divers";
                int catCount = perCategory.getOrDefault(cat, 0);
                if (catCount >= 2) continue; // max 2 par catégorie
                featuredIds.add(o.getId());
                perCategory.put(cat, catCount + 1);
                kept++;
            }
        }

        List<Offer> selected = new ArrayList<>();
        for (Offer o : offers) {
            if (featuredIds.contains(o.getId())) {
                o.setFeatured(true);
                selected.add(o);
            }
        }
        offerRepository.saveAll(selected);
        return selected.size();
    }

    private String dedupeKey(Offer o) {
        String merchant = o.getMerchant() == null ? "?" : String.valueOf(o.getMerchant().getId());
        String coupon = normalize(o.getCouponCode());
        if (!coupon.isBlank()) {
            return merchant + "|coupon|" + coupon;
        }
        String title = normalize(o.getProduct() == null ? null : o.getProduct().getTitle());
        String url = normalizeUrl(o.getUrl());
        return merchant + "|title|" + title + "|url|" + url;
    }

    private double score(Offer o) {
        double s = 0;
        if (o.getCouponCode() != null && !o.getCouponCode().isBlank()) s += 40;
        if (o.getImageUrl() != null && !o.getImageUrl().isBlank()) s += 10;
        if (o.isInStock()) s += 5;
        BigDecimal price = o.getPrice() == null ? BigDecimal.ZERO : o.getPrice();
        // Pour promo sans prix, on garde un score de base correct
        if (price.compareTo(BigDecimal.ZERO) > 0) s += 20;
        // plus récent
        if (o.getSeenAt() != null) s += 5;
        // titre propre
        if (o.getProduct() != null && o.getProduct().getTitle() != null && o.getProduct().getTitle().length() > 10) s += 5;
        return s;
    }

    private String normalize(String v) {
        if (v == null) return "";
        return v.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
    }

    private String normalizeUrl(String url) {
        if (url == null) return "";
        try {
            java.net.URI uri = java.net.URI.create(url.trim());
            String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);
            return (uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT)) + path;
        } catch (Exception e) {
            return normalize(url);
        }
    }
}
