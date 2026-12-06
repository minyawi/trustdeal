package com.trustdeal.trust;

import com.trustdeal.domain.Merchant;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class TrustEngineTest {

    private final TrustEngine engine = new TrustEngine();

    @Test
    void shouldGiveLowRiskToSeriousMerchant() {
        Merchant merchant = new Merchant();
        merchant.setName("TechNova");
        merchant.setLegalName("TechNova SAS");
        merchant.setSiren("81234567800021");
        merchant.setDomainCreatedAt(LocalDate.now().minusYears(8));
        merchant.setRating(4.6);
        merchant.setReviewCount(1240);
        merchant.setAcceptsCard(true);
        merchant.setAcceptsPaypal(true);
        merchant.setReturnDays(30);
        merchant.setHasCgv(true);
        merchant.setHasContactPage(true);
        merchant.setIncidents(0);

        TrustScoreDto score = engine.compute(merchant);

        assertThat(score.score()).isGreaterThan(80);
        assertThat(score.level()).isEqualTo("FAIBLE");
        assertThat(score.flags()).isEmpty();
    }

    @Test
    void shouldFlagRiskyMerchant() {
        Merchant merchant = new Merchant();
        merchant.setName("ElectroPasCher");
        merchant.setDomainCreatedAt(LocalDate.now().minusMonths(3));
        merchant.setRating(2.1);
        merchant.setReviewCount(23);
        merchant.setWireOnly(true);
        merchant.setReturnDays(0);
        merchant.setHasCgv(false);
        merchant.setHasContactPage(false);
        merchant.setIncidents(12);

        TrustScoreDto score = engine.compute(merchant);

        assertThat(score.score()).isLessThan(40);
        assertThat(score.level()).isEqualTo("ÉLEVÉ");
        assertThat(score.flags()).contains(
                "Entité légale non identifiable",
                "Domaine récent (moins d'un an)",
                "Paiement par virement uniquement",
                "CGV absentes",
                "Litiges signalés"
        );
    }
}
