package com.trustdeal.trust;

import com.trustdeal.domain.Merchant;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Moteur de confiance explicable.
 *
 * Le score n'est pas une garantie : c'est une synthèse pondérée de signaux
 * vérifiables. Une donnée manquante n'est pas traitée comme un mauvais signal :
 * elle reçoit une note neutre et fait surtout baisser le niveau de confiance.
 */
@Component
public class TrustEngine {

    public TrustScoreDto compute(Merchant m) {
        List<TrustSignalDto> signals = new ArrayList<>();
        List<String> flags = new ArrayList<>();

        // Un profil « connu » contient au moins un fait vérifiable sur le vendeur.
        // Il permet de distinguer « information absente » de « fait négatif avéré ».
        boolean profileKnown = StringUtils.hasText(m.getLegalName())
                || m.getDomainCreatedAt() != null
                || m.getRating() > 0
                || m.getReviewCount() > 0
                || m.isAcceptsCard()
                || m.isAcceptsPaypal()
                || m.isWireOnly();

        // 1. Identité légale — 20 %
        boolean legal = StringUtils.hasText(m.getLegalName()) && StringUtils.hasText(m.getSiren());
        if (legal) {
            signals.add(new TrustSignalDto("Identité légale", 1.0, 20,
                    "SIREN " + m.getSiren() + " vérifié"));
        } else if (profileKnown) {
            signals.add(new TrustSignalDto("Identité légale", 0.1, 20,
                    "Entité légale non identifiable"));
            flags.add("Entité légale non identifiable");
        } else {
            signals.add(new TrustSignalDto("Identité légale", 0.5, 20,
                    "Information indisponible — score neutre"));
        }

        // 2. Ancienneté du domaine — 10 %
        if (m.getDomainCreatedAt() == null) {
            signals.add(new TrustSignalDto("Ancienneté du domaine", 0.5, 10,
                    "Date de création inconnue — score neutre"));
        } else {
            signals.add(new TrustSignalDto("Ancienneté du domaine",
                    domainScore(m.getDomainCreatedAt()), 10,
                    "Domaine créé le " + m.getDomainCreatedAt()));
            if (ChronoUnit.MONTHS.between(m.getDomainCreatedAt(), LocalDate.now()) < 12) {
                flags.add("Domaine récent (moins d'un an)");
            }
        }

        // 3. Réputation — 20 %
        if (m.getReviewCount() <= 0) {
            signals.add(new TrustSignalDto("Réputation", 0.5, 20,
                    "Aucun avis vérifié — score neutre"));
        } else {
            signals.add(new TrustSignalDto("Réputation", reputationScore(m), 20,
                    String.format("Note %.1f/5 sur %d avis", m.getRating(), m.getReviewCount())));
            if (m.getRating() < 3.0) {
                flags.add("Note client faible");
            }
        }

        // 4. Paiement et remboursement — 15 %
        boolean paymentKnown = m.isAcceptsCard() || m.isAcceptsPaypal() || m.isWireOnly();
        if (!paymentKnown) {
            signals.add(new TrustSignalDto("Paiement et remboursement", 0.5, 15,
                    "Moyens de paiement non renseignés — score neutre"));
        } else {
            signals.add(new TrustSignalDto("Paiement et remboursement", paymentScore(m), 15,
                    m.isWireOnly() ? "Virement uniquement"
                            : (m.isAcceptsPaypal() ? "Carte + PayPal" : "Carte bancaire")));
            if (m.isWireOnly()) {
                flags.add("Paiement par virement uniquement");
            }
        }

        // 5. Politiques de vente — 10 %
        boolean policyKnown = profileKnown || m.isHasCgv() || m.isHasContactPage() || m.getReturnDays() > 0;
        if (!policyKnown) {
            signals.add(new TrustSignalDto("Politiques de vente", 0.5, 10,
                    "Conditions non renseignées — score neutre"));
        } else {
            signals.add(new TrustSignalDto("Politiques de vente", policyScore(m), 10,
                    String.format("Retours %d j, CGV %s, contact %s",
                            m.getReturnDays(),
                            m.isHasCgv() ? "présentes" : "absentes",
                            m.isHasContactPage() ? "disponible" : "absent")));
            if (!m.isHasCgv()) {
                flags.add("CGV absentes");
            }
        }

        // 6. Litiges et incidents — 10 %
        signals.add(new TrustSignalDto("Litiges et incidents", incidentScore(m.getIncidents()), 10,
                m.getIncidents() <= 0
                        ? "Aucun incident signalé"
                        : m.getIncidents() + " incident(s) signalé(s)"));
        if (m.getIncidents() >= 3) {
            flags.add("Litiges signalés");
        }
        if (m.isBlacklisted()) {
            flags.add("Vendeur blacklisté");
        }

        // 7. Vérification réseau/source — 15 %
        // Un marchand vérifié ou une grande plateforme connue est un signal positif.
        boolean knownTrusted = isKnownTrustedDomain(m.getDomain());
        double verificationScore = m.isVerified() ? 1.0 : (knownTrusted ? 0.9 : 0.5);
        signals.add(new TrustSignalDto("Vérification source",
                verificationScore, 15,
                m.isVerified()
                        ? "Marchand vérifié par une source fiable"
                        : knownTrusted
                            ? "Marchand connu (grande plateforme reconnue) — signal positif"
                            : "Vérification source non disponible — score neutre"));

        double weighted = signals.stream()
                .mapToDouble(s -> s.score() * s.weight())
                .sum() / 100.0;

        // Les grandes plateformes connues (ex: Amazon) inspirent confiance par défaut,
        // sans prétendre "zéro risque".
        if (isKnownTrustedDomain(m.getDomain())) {
            weighted = Math.max(weighted, 0.82);
        }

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
            return 0.5;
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
        return 0.5;
    }

    private double policyScore(Merchant m) {
        double score = m.getReturnDays() >= 14 ? 0.4 : 0.2;
        if (m.isHasCgv()) score += 0.3;
        if (m.isHasContactPage()) score += 0.3;
        return score;
    }

    private double incidentScore(int incidents) {
        if (incidents <= 0) return 0.8; // neutre-positif : aucune plainte connue
        if (incidents <= 2) return 0.7;
        if (incidents <= 5) return 0.4;
        return 0.1;
    }

    private boolean isKnownTrustedDomain(String domain) {
        if (domain == null) return false;
        String d = domain.toLowerCase(Locale.ROOT).trim();
        if (d.startsWith("www.")) d = d.substring(4);
        return d.equals("amazon.fr") || d.equals("amazon.com") || d.endsWith(".amazon.fr") || d.endsWith(".amazon.com")
                || d.equals("fnac.com") || d.equals("darty.com") || d.equals("boulanger.com")
                || d.equals("cdiscount.com") || d.equals("carrefour.fr") || d.equals("e.leclerc")
                || d.equals("leclerc.com") || d.equals("intermarche.com") || d.equals("auchan.fr") || d.equals("lidl.fr")
                || d.equals("decathlon.fr") || d.equals("leroymerlin.fr") || d.equals("backmarket.fr") || d.equals("ldlc.com")
                || d.equals("laredoute.fr") || d.equals("monoprix.fr") || d.equals("castorama.fr") || d.equals("conforama.fr")
                || d.equals("micromania.fr") || d.equals("sephora.fr") || d.equals("rueducommerce.fr") || d.equals("materiel.net")
                || d.equals("galerieslafayette.com") || d.equals("showroomprive.com") || d.equals("veepee.fr");
    }

    private double confidenceScore(Merchant m) {
        double coverage = 0;
        if (StringUtils.hasText(m.getLegalName()) && StringUtils.hasText(m.getSiren())) coverage += 0.2;
        if (m.getDomainCreatedAt() != null) coverage += 0.2;
        if (m.getReviewCount() > 0) coverage += 0.2;
        if (m.isHasCgv() && m.isHasContactPage()) coverage += 0.2;
        if (m.isVerified()) coverage += 0.2;
        return coverage;
    }

    private double round(double value, int digits) {
        double factor = Math.pow(10, digits);
        return Math.round(value * factor) / factor;
    }
}
