package com.trustdeal.deals;

public record DealSubmissionResult(
        boolean accepted,
        Long offerId,
        Double discountPct,
        String message
) {
    public static DealSubmissionResult accepted(Long offerId, Double discountPct, String message) {
        return new DealSubmissionResult(true, offerId, discountPct, message);
    }
    public static DealSubmissionResult rejected(String message) {
        return new DealSubmissionResult(false, null, null, message);
    }
}
