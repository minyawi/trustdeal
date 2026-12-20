package com.trustdeal.deals;

import java.math.BigDecimal;

public record DealSubmissionRequest(
        String title,
        String url,
        BigDecimal price,
        BigDecimal listPrice,
        String merchantName,
        String category,
        String imageUrl
) {}
