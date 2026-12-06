package com.trustdeal.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Journal d'une exécution de collecte pour une source.
 * Permet de suivre la fraîcheur des flux et de diagnostiquer les rejets.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
public class IngestionRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String source;

    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;

    @Enumerated(EnumType.STRING)
    private IngestionStatus status;

    private int itemsRead;
    private int itemsCreated;
    private int itemsUpdated;
    private int itemsSkipped;

    @Column(length = 1000)
    private String message;
}
