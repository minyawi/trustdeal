package com.trustdeal;

import com.trustdeal.repo.MerchantRepository;
import com.trustdeal.repo.PricePointRepository;
import com.trustdeal.repo.ProductRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class IngestionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MerchantRepository merchantRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private PricePointRepository pricePointRepository;

    @Test
    void shouldIngestFeedIdempotently() throws Exception {
        mockMvc.perform(post("/api/ingestion/run"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].source").value("demo-affiliate"))
                .andExpect(jsonPath("$[0].status").value("SUCCESS"))
                .andExpect(jsonPath("$[0].itemsRead").value(4))
                .andExpect(jsonPath("$[0].itemsCreated").value(2))
                .andExpect(jsonPath("$[0].itemsUpdated").value(1))
                .andExpect(jsonPath("$[0].itemsSkipped").value(1));

        mockMvc.perform(get("/api/deals"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(16))
                .andExpect(jsonPath("$[?(@.title == 'Enceinte Bluetooth JBL Charge 5')]").isNotEmpty())
                .andExpect(jsonPath("$[?(@.merchantDomain == 'pixelstore.example')]").isNotEmpty());

        // Deuxième passage : aucune offre dupliquée, les prix sont mis à jour.
        mockMvc.perform(post("/api/ingestion/run"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("SUCCESS"))
                .andExpect(jsonPath("$[0].itemsCreated").value(0))
                .andExpect(jsonPath("$[0].itemsUpdated").value(3))
                .andExpect(jsonPath("$[0].itemsSkipped").value(1));

        mockMvc.perform(get("/api/deals"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(16));

        Long merchantId = merchantRepository.findByDomain("pixelstore.example")
                .orElseThrow()
                .getId();
        Long productId = productRepository.findByGtin("6925281942526")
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
