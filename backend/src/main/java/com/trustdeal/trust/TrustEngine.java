package com.trustdeal.trust;

import com.trustdeal.domain.Merchant;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Moteur de confiance explicable.
 *
 * Le score n'est pas une garantie : c'est une synthèse pondérée de signaux
 * vérifiables, accompagnée d'un niveau de confiance sur la donnée disponible.
 */
@Component
public class TrustEngine {

    public TrustScoreDto compute(Merchant m) {
        List<TrustSignalDto> signals = new ArrayList<>();
        List<String> flags = new ArrayList<>();

        boolean legal = StringUtils.hasText(m.getLegalName()) && StringUtils.hasText(m.getSiren());
        signals.add(new TrustSignalDto(
                "Identité légale",
                legal ? 1.0 : 0.05,
                20,
                legal ? "SIREN " + m.getSiren() : "Entité légale non identifiable"
        ));
        if (!legal) {
            flags.add("Entité légale non identifiable");
        }

        double domainScore = domainScore(m.getDomainCreatedAt());
        signals.add(new TrustSignalDto(
                "Ancienneté du domaine",
                domainScore,
                15,
                m.getDomainCreatedAt() == null
                        ? "Date de création inconnue"
                        : "Domaine créé le " + m.getDomainCreatedAt()
        ));
        if (m.getDomainCreatedAt() != null
                && ChronoUnit.MONTHS.between(m.getDomainCreatedAt(), LocalDate.now()) < 12) {
            flags.add("Domaine récent (moins d'un an)");
        }

        double reputation = reputationScore(m);
        signals.add(new TrustSignalDto(
                "Réputation",
                reputation,
                25,
                String.format("Note %.1f/5 sur %d avis", m.getRating(), m.getReviewCount())
        ));
        if (m.getRating() < 3.0) {
            flags.add("Note client faible");
        }

        double payment = paymentScore(m);
        signals.add(new TrustSignalDto(
                "Paiement et remboursement",
                payment,
                15,
                m.isWireOnly() ? "Virement uniquement" : (m.isAcceptsPaypal() ? "Carte + PayPal" : "Carte bancaire")
        ));
        if (m.isWireOnly()) {
            flags.add("Paiement par virement uniquement");
        }

        double policy = policyScore(m);
        signals.add(new TrustSignalDto(
                "Politiques de vente",
                policy,
                15,
                String.format("Retours %d j, CGV %s, contact %s",
                        m.getReturnDays(),
                        m.isHasCgv() ? "présentes" : "absentes",
                        m.isHasContactPage() ? "disponible" : "absent")
        ));
        if (!m.isHasCgv()) {
            flags.add("CGV absentes");
        }

        double incidentScore = incidentScore(m.getIncidents());
        signals.add(new TrustSignalDto(
                "Litiges et incidents",
                incidentScore,
                10,
                m.getIncidents() + " incident(s) signalé(s)"
        ));
        if (m.getIncidents() >= 3) {
            flags.add("Litiges signalés");
        }
        if (m.isBlacklisted()) {
            flags.add("Vendeur blacklisté");
        }

        double weighted = signals.stream()
                .mapToDouble(s -> s.score() * s.weight())
                .sum() / 100.0;

        if (m.isBlacklisted()) {
            weighted = Math.min(weighted, 0.15);
        }

        double confidence = confidenceScore(m);
        double score = round(weighted * 100, 1);

        String level = score >= 80 ? "FAIBLE" : score >= 60 ? "MOYEN" : "ÉLEVÉ";

        return new TrustScoreDto(
                score,
                round(confidence * 100, 0),
                level,
                signals,
                flags,
                LocalDateTime.now()
        );
    }

    private double domainScore(LocalDate createdAt) {
        if (createdAt == null) {
            return 0.1;
        }
        long months = ChronoUnit.MONTHS.between(createdAt, LocalDate.now());
        if (months >= 60) return 1.0;
        if (months >= 24) return 0.85;
        if (months >= 12) return 0.7;
        if (months >= 6) return 0.45;
        return 0.1;
    }

    private double reputationScore(Merchant m) {
        double ratingPart = Math.max(0, Math.min(5, m.getRating())) / 5.0;
        double volumePart = 0.5 + 0.5 * Math.min(m.getReviewCount() / 500.0, 1.0);
        return ratingPart * volumePart;
    }

    private double paymentScore(Merchant m) {
        if (m.isWireOnly()) return 0.1;
        if (m.isAcceptsCard() && m.isAcceptsPaypal()) return 1.0;
        if (m.isAcceptsCard()) return 0.8;
        if (m.isAcceptsPaypal()) return 0.65;
        return 0.2;
    }

    private double policyScore(Merchant m) {
        double score = m.getReturnDays() >= 14 ? 0.4 : 0.2;
        if (m.isHasCgv()) score += 0.3;
        if (m.isHasContactPage()) score += 0.3;
        return score;
    }

    private double incidentScore(int incidents) {
        if (incidents <= 0) return 1.0;
        if (incidents <= 2) return 0.7;
        if (incidents <= 5) return 0.4;
        return 0.1;
    }

    private double confidenceScore(Merchant m) {
        double coverage = 0;
        if (StringUtils.hasText(m.getLegalName())) coverage += 0.25;
        if (m.getDomainCreatedAt() != null) coverage += 0.25;
        if (m.getReviewCount() > 0) coverage += 0.25;
        if (m.isHasCgv() && m.isHasContactPage()) coverage += 0.25;
        return coverage;
    }

    private double round(double value, int digits) {
        double factor = Math.pow(10, digits);
        return Math.round(value * factor) / factor;
    }
}
