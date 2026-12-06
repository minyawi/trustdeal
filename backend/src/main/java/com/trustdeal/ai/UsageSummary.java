package com.trustdeal.ai;

import java.time.LocalDate;

public record UsageSummary(
        String userId,
        LocalDate day,
        boolean remoteEnabled,
        int requestsToday,
        int dailyRequestLimit,
        long monthCostMicros,
        double monthCostUsd,
        double monthlyBudgetUsd,
        double remainingUsd,
        double inputPricePerMillionUsd,
        double outputPricePerMillionUsd
) {
}
