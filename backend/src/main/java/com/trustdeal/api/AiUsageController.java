package com.trustdeal.api;

import com.trustdeal.ai.AiBudgetGuard;
import com.trustdeal.ai.UsageSummary;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai")
public class AiUsageController {

    private final AiBudgetGuard budgetGuard;

    public AiUsageController(AiBudgetGuard budgetGuard) {
        this.budgetGuard = budgetGuard;
    }

    @GetMapping("/usage")
    public UsageSummary usage(@RequestParam(defaultValue = "demo") String userId) {
        return budgetGuard.summary(userId);
    }
}
