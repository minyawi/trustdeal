package com.trustdeal.api;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AlertDto(
        Long id,
        String reason,
        LocalDateTime createdAt,
        boolean read,
        String productTitle,
        String merchantName,
        BigDecimal price,
        Long offerId
) {
}
