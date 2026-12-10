package com.trustdeal;

import com.trustdeal.domain.IngestionRun;
import com.trustdeal.domain.IngestionStatus;
import com.trustdeal.ingest.IngestionOrchestrator;
import com.trustdeal.repo.MerchantRepository;
import com.trustdeal.repo.PricePointRepository;
import com.trustdeal.repo.ProductRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Vérifie le connecteur affilié de bout en bout : lecture CSV, mapping,
 * validation, upsert et idempotence.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("affiliate-test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AffiliateIngestionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MerchantRepository merchantRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private PricePointRepository pricePointRepository;

    @Autowired
    private IngestionOrchestrator orchestrator;

    @Test
    void shouldIngestAffiliateCsvIdempotently() throws Exception {
        List<IngestionRun> runs = orchestrator.runAll();
        assertThat(runs).hasSize(1);
        IngestionRun run = runs.get(0);
        assertThat(run.getSource()).isEqualTo("affiliate");
        assertThat(run.getStatus()).isEqualTo(IngestionStatus.SUCCESS);
        assertThat(run.getItemsRead()).isEqualTo(2);
        assertThat(run.getItemsCreated()).isEqualTo(2);
        assertThat(run.getItemsUpdated()).isZero();
        assertThat(run.getItemsSkipped()).isZero();

        mockMvc.perform(get("/api/ingestion/sources"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("affiliate"));

        mockMvc.perform(get("/api/deals").param("featured", "false").param("promo", "false").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.title == 'Tapis de yoga premium')]").isNotEmpty())
                .andExpect(jsonPath("$.items[?(@.merchantDomain == 'yogapro.example')]").isNotEmpty())
                .andExpect(jsonPath("$.items[?(@.title == 'Haltères 10 kg')]").isNotEmpty());

        // Deuxième collecte : mise à jour, aucun doublon.
        IngestionRun second = orchestrator.runAll().get(0);
        assertThat(second.getStatus()).isEqualTo(IngestionStatus.SUCCESS);
        assertThat(second.getItemsCreated()).isZero();
        assertThat(second.getItemsUpdated()).isEqualTo(2);
        assertThat(second.getItemsSkipped()).isZero();

        Long merchantId = merchantRepository.findByDomain("yogapro.example")
                .orElseThrow()
                .getId();
        Long productId = productRepository.findByGtin("3700000000011")
                .orElseThrow()
                .getId();

        assertThat(pricePointRepository.countByProductIdAndMerchantIdAndDate(
                productId, merchantId, LocalDate.now()))
                .isEqualTo(1);

        mockMvc.perform(get("/api/ingestion/runs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }
}
