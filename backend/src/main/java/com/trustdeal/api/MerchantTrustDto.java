package com.trustdeal.api;

import com.trustdeal.trust.TrustScoreDto;

public record MerchantTrustDto(
        Long id,
        String name,
        String domain,
        String description,
        TrustScoreDto trust
) {
}
