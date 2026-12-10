package com.trustdeal.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Getter
@Setter
@NoArgsConstructor
public class Merchant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private String domain;
    private String legalName;
    private String siren;
    private String country;
    private LocalDate domainCreatedAt;
    private double rating;
    private int reviewCount;
    private boolean acceptsCard;
    private boolean acceptsPaypal;
    private boolean wireOnly;
    private int returnDays;
    private boolean hasCgv;
    private boolean hasContactPage;
    private boolean blacklisted;
    private int incidents;
    /** Marchand confirmé par un réseau affilié actif (ex. Awin). */
    private boolean verified;

    @Column(length = 1000)
    private String description;
}
