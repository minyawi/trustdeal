package com.trustdeal.deals;

import java.math.BigDecimal;
import java.util.List;

public record DealDto(
        Long offerId,
        String title,
        String brand,
        String category,
        String merchantName,
        String merchantDomain,
        String country,
        BigDecimal price,
        BigDecimal listPrice,
        BigDecimal shipping,
        BigDecimal totalPrice,
        BigDecimal referencePrice,
        double discountPct,
        boolean promo,
        String promoType,
        double trustScore,
        String trustLevel,
        double dealScore,
        String explanation,
        String url,
        String couponCode,
        boolean suspicious,
        List<String> flags,
        String imageUrl,
        boolean featured,
        String hotLevel,
        boolean urlVerified
) {
}
