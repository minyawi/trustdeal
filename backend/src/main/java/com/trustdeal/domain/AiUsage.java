package com.trustdeal.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/**
 * Consommation IA agrégée par utilisateur et par jour.
 * Sert à appliquer des plafonds avant tout appel payant.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(
        name = "ai_usage",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "usage_day"})
)
public class AiUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private String userId;

    @Column(name = "usage_day", nullable = false)
    private LocalDate day;

    private int requests;

    private long promptTokens;

    private long completionTokens;

    private long estimatedCostMicros;
}
