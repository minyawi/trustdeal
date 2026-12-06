package com.trustdeal.ai;

import com.trustdeal.domain.AiUsage;
import com.trustdeal.repo.AiUsageRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Locale;

/**
 * Applique les plafonds de coût de l'IA avant chaque appel distant.
 *
 * Le mode local (sans clé API) est gratuit et n'est jamais bloqué.
 * Les plafonds sont volontairement simples : quota quotidien par utilisateur et
 * budget mensuel global. Ils sont configurables et vérifiés avant l'appel.
 */
@Service
public class AiBudgetGuard {

    private final AiUsageRepository usageRepository;

    @Value("${trustdeal.ai.api-key:}")
    private String apiKey;

    @Value("${trustdeal.ai.daily-requests-per-user:20}")
    private int dailyRequestLimit;

    @Value("${trustdeal.ai.monthly-budget-usd:5.0}")
    private double monthlyBudgetUsd;

    @Value("${trustdeal.ai.input-price-per-million-usd:0.15}")
    private double inputPricePerMillionUsd;

    @Value("${trustdeal.ai.output-price-per-million-usd:0.60}")
    private double outputPricePerMillionUsd;

    public AiBudgetGuard(AiUsageRepository usageRepository) {
        this.usageRepository = usageRepository;
    }

    public boolean remoteEnabled() {
        return apiKey != null && !apiKey.isBlank();
    }

    public Decision check(String userId) {
        LocalDate today = LocalDate.now();

        AiUsage todayUsage = usageRepository.findByUserIdAndDay(userId, today).orElse(null);
        if (todayUsage != null && todayUsage.getRequests() >= dailyRequestLimit) {
            return new Decision(false,
                    "plafond quotidien de " + dailyRequestLimit + " requêtes atteint");
        }

        long monthCost = usageRepository.sumCostBetween(today.withDayOfMonth(1), today);
        if (monthCost >= usdToMicros(monthlyBudgetUsd)) {
            return new Decision(false,
                    String.format(Locale.FRANCE, "budget mensuel de %.2f $ atteint", monthlyBudgetUsd));
        }

        return new Decision(true, null);
    }

    @Transactional
    public void record(String userId, long promptTokens, long completionTokens) {
        LocalDate today = LocalDate.now();
        AiUsage usage = usageRepository.findByUserIdAndDay(userId, today).orElseGet(() -> {
            AiUsage created = new AiUsage();
            created.setUserId(userId);
            created.setDay(today);
            return created;
        });

        usage.setRequests(usage.getRequests() + 1);
        usage.setPromptTokens(usage.getPromptTokens() + promptTokens);
        usage.setCompletionTokens(usage.getCompletionTokens() + completionTokens);
        usage.setEstimatedCostMicros(usage.getEstimatedCostMicros()
                + estimateCostMicros(promptTokens, completionTokens));

        usageRepository.save(usage);
    }

    public UsageSummary summary(String userId) {
        LocalDate today = LocalDate.now();
        AiUsage todayUsage = usageRepository.findByUserIdAndDay(userId, today).orElse(null);
        long monthCost = usageRepository.sumCostBetween(today.withDayOfMonth(1), today);

        return new UsageSummary(
                userId,
                today,
                remoteEnabled(),
                todayUsage == null ? 0 : todayUsage.getRequests(),
                dailyRequestLimit,
                monthCost,
                monthCost / 1_000_000.0,
                monthlyBudgetUsd,
                Math.max(0, monthlyBudgetUsd - monthCost / 1_000_000.0),
                inputPricePerMillionUsd,
                outputPricePerMillionUsd
        );
    }

    private long estimateCostMicros(long promptTokens, long completionTokens) {
        // (tokens / 1e6) * prix * 1e6 = tokens * prix
        return Math.round(promptTokens * inputPricePerMillionUsd
                + completionTokens * outputPricePerMillionUsd);
    }

    private long usdToMicros(double usd) {
        return Math.round(usd * 1_000_000);
    }

    public record Decision(boolean allowed, String reason) {
    }
}
