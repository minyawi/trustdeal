package com.trustdeal.trust;

import java.time.LocalDateTime;
import java.util.List;

public record TrustScoreDto(
        double score,
        double confidence,
        String level,
        List<TrustSignalDto> signals,
        List<String> flags,
        LocalDateTime computedAt
) {
}
