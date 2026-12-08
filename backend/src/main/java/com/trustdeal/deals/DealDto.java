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
        BigDecimal price,
        BigDecimal shipping,
        BigDecimal totalPrice,
        BigDecimal referencePrice,
        double discountPct,
        double trustScore,
        String trustLevel,
        double dealScore,
        String explanation,
        String url,
        String couponCode,
        boolean suspicious,
        List<String> flags,
        String imageUrl,
        boolean featured
) {
}
