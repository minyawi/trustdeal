package com.trustdeal.trust;

public record TrustSignalDto(
        String label,
        double score,
        double weight,
        String detail
) {
}
