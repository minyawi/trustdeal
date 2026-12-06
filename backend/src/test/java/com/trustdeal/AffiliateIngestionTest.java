package com.trustdeal;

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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

    @Test
    void shouldIngestAffiliateCsvIdempotently() throws Exception {
        mockMvc.perform(post("/api/ingestion/run"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].source").value("affiliate"))
                .andExpect(jsonPath("$[0].status").value("SUCCESS"))
                .andExpect(jsonPath("$[0].itemsRead").value(2))
                .andExpect(jsonPath("$[0].itemsCreated").value(2))
                .andExpect(jsonPath("$[0].itemsUpdated").value(0))
                .andExpect(jsonPath("$[0].itemsSkipped").value(0));

        mockMvc.perform(get("/api/ingestion/sources"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("affiliate"));

        mockMvc.perform(get("/api/deals"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.title == 'Tapis de yoga premium')]").isNotEmpty())
                .andExpect(jsonPath("$[?(@.merchantDomain == 'yogapro.example')]").isNotEmpty())
                .andExpect(jsonPath("$[?(@.title == 'Haltères 10 kg')]").isNotEmpty());

        // Deuxième collecte : mise à jour, aucun doublon.
        mockMvc.perform(post("/api/ingestion/run"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("SUCCESS"))
                .andExpect(jsonPath("$[0].itemsCreated").value(0))
                .andExpect(jsonPath("$[0].itemsUpdated").value(2))
                .andExpect(jsonPath("$[0].itemsSkipped").value(0));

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
