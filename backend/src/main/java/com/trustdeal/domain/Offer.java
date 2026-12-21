package com.trustdeal.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@NoArgsConstructor
public class Offer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    private Product product;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    private Merchant merchant;

    private BigDecimal price;
    /** Prix de référence affiché par le vendeur (prix barré / prix conseillé). */
    private BigDecimal listPrice;
    private BigDecimal shipping;
    private String currency;
    private String url;
    private boolean urlVerified = false;
    @Column(name = "fallback_url", length = 1000)
    private String fallbackUrl;
    private boolean inStock;
    private String couponCode;
    private String imageUrl;
    private boolean featured = true;
    /** Niveau HOT détecté (HOT, SUPER_HOT) ou null. */
    private String hotLevel;
    private LocalDateTime seenAt;
}
