package com.trustdeal.ingest;

import java.math.BigDecimal;

/**
 * Offre brute issue d'un flux, avant normalisation et déduplication.
 */
public record RawOffer(
        String externalId,
        String gtin,
        String title,
        String brand,
        String category,
        String description,
        RawMerchant merchant,
        BigDecimal price,
        BigDecimal listPrice,
        BigDecimal shipping,
        String currency,
        String url,
        Boolean inStock,
        String couponCode,
        String imageUrl,
        String hotLevel,
        boolean urlVerified,
        String fallbackUrl
) {
    public RawOffer(String externalId, String gtin, String title, String brand, String category, String description,
                    RawMerchant merchant, BigDecimal price, BigDecimal listPrice, BigDecimal shipping,
                    String currency, String url, Boolean inStock, String couponCode, String imageUrl) {
        this(externalId, gtin, title, brand, category, description, merchant, price, listPrice, shipping,
                currency, url, inStock, couponCode, imageUrl, null, false, null);
    }

    public RawOffer(String externalId, String gtin, String title, String brand, String category, String description,
                    RawMerchant merchant, BigDecimal price, BigDecimal listPrice, BigDecimal shipping,
                    String currency, String url, Boolean inStock, String couponCode, String imageUrl, String hotLevel) {
        this(externalId, gtin, title, brand, category, description, merchant, price, listPrice, shipping,
                currency, url, inStock, couponCode, imageUrl, hotLevel, false, null);
    }
}
