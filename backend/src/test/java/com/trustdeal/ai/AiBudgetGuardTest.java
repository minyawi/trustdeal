package com.trustdeal.ai;

import com.trustdeal.domain.AiUsage;
import com.trustdeal.repo.AiUsageRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiBudgetGuardTest {

    private final AiUsageRepository repository = mock(AiUsageRepository.class);
    private final AiBudgetGuard guard = new AiBudgetGuard(repository);

    @Test
    void shouldBlockWhenDailyLimitIsReached() {
        ReflectionTestUtils.setField(guard, "dailyRequestLimit", 5);
        ReflectionTestUtils.setField(guard, "monthlyBudgetUsd", 5.0);

        AiUsage usage = new AiUsage();
        usage.setRequests(5);
        when(repository.findByUserIdAndDay("demo", LocalDate.now()))
                .thenReturn(Optional.of(usage));
        when(repository.sumCostBetween(any(), any())).thenReturn(0L);

        AiBudgetGuard.Decision decision = guard.check("demo");

        assertThat(decision.allowed()).isFalse();
        assertThat(decision.reason()).contains("quotidien");
    }

    @Test
    void shouldBlockWhenMonthlyBudgetIsReached() {
        ReflectionTestUtils.setField(guard, "dailyRequestLimit", 20);
        ReflectionTestUtils.setField(guard, "monthlyBudgetUsd", 5.0);

        when(repository.findByUserIdAndDay("demo", LocalDate.now()))
                .thenReturn(Optional.empty());
        when(repository.sumCostBetween(any(), any())).thenReturn(5_000_000L);

        AiBudgetGuard.Decision decision = guard.check("demo");

        assertThat(decision.allowed()).isFalse();
        assertThat(decision.reason()).contains("budget mensuel");
    }

    @Test
    void shouldEstimateCostInMicroDollars() {
        ReflectionTestUtils.setField(guard, "inputPricePerMillionUsd", 0.15);
        ReflectionTestUtils.setField(guard, "outputPricePerMillionUsd", 0.60);

        when(repository.findByUserIdAndDay("demo", LocalDate.now()))
                .thenReturn(Optional.empty());

        guard.record("demo", 1_000_000, 1_000_000);

        ArgumentCaptor<AiUsage> captor = ArgumentCaptor.forClass(AiUsage.class);
        verify(repository).save(captor.capture());

        AiUsage saved = captor.getValue();
        assertThat(saved.getRequests()).isEqualTo(1);
        assertThat(saved.getPromptTokens()).isEqualTo(1_000_000);
        assertThat(saved.getEstimatedCostMicros()).isEqualTo(750_000);
    }
}
