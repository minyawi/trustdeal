package com.trustdeal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class TrustDealApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldExposeSeededDeals() throws Exception {
        mockMvc.perform(get("/api/deals").param("featured", "false").param("promo", "false").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(14)))
                .andExpect(jsonPath("$.items[0].dealScore").isNumber())
                .andExpect(jsonPath("$.items[0].trustLevel").exists());
    }

    @Test
    void shouldExposeDealDetailWithHistoryAndTrustSignals() throws Exception {
        mockMvc.perform(get("/api/deals/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deal.title").exists())
                .andExpect(jsonPath("$.history.length()").value(12))
                .andExpect(jsonPath("$.trust.signals.length()").value(7));
    }

    @Test
    void shouldAnswerAgentQuestionWithBudget() throws Exception {
        mockMvc.perform(post("/api/agent/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Je cherche un casque sous 500 euros\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").isNotEmpty())
                .andExpect(jsonPath("$.steps.length()").value(6))
                .andExpect(jsonPath("$.deals.length()").isNotEmpty());
    }

    @Test
    void shouldExposeMerchantTrustScores() throws Exception {
        mockMvc.perform(get("/api/merchants"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$[0].trust.signals.length()").value(7));
    }

    @Test
    void shouldExposeAiBudgetUsageWithoutRemoteKey() throws Exception {
        mockMvc.perform(get("/api/ai/usage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.remoteEnabled").value(false))
                .andExpect(jsonPath("$.dailyRequestLimit").value(20))
                .andExpect(jsonPath("$.monthlyBudgetUsd").value(5.0))
                .andExpect(jsonPath("$.monthCostUsd").value(0.0));
    }

    @Test
    void shouldListIngestionSources() throws Exception {
        mockMvc.perform(get("/api/ingestion/sources"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("demo-affiliate"));
    }
}
