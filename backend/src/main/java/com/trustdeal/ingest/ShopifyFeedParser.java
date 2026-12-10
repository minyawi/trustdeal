package com.trustdeal.ingest;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Transforme un flux Shopify /products.json en offres normalisées.
 * Le parsing est isolé du HTTP pour être testable sans réseau.
 */
@Component
public class ShopifyFeedParser {

    private final ObjectMapper objectMapper;

    public ShopifyFeedParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public List<RawOffer> parse(String json, ShopifySourceProperties.Store store, String currency) {
        try {
            ShopifyFeed feed = objectMapper.readValue(json, ShopifyFeed.class);
            if (feed.products() == null || feed.products().isEmpty()) {
                return List.of();
            }

            String domain = normalizeDomain(store.getDomain());
            List<RawOffer> offers = new ArrayList<>();

            for (ShopifyProduct product : feed.products()) {
                if (product.variants() == null || product.variants().isEmpty()) {
                    continue;
                }
                for (ShopifyVariant variant : product.variants()) {
                    RawOffer offer = toOffer(product, variant, store, domain, currency);
                    if (offer != null) {
                        offers.add(offer);
                    }
                }
            }
            return offers;
        } catch (Exception e) {
            throw new IllegalStateException("Flux Shopify illisible pour " + store.getDomain(), e);
        }
    }

    private RawOffer toOffer(ShopifyProduct product,
                             ShopifyVariant variant,
                             ShopifySourceProperties.Store store,
                             String domain,
                             String currency) {
        if (variant.price() == null || variant.price().isBlank()) {
            return null;
        }

        BigDecimal price;
        try {
            price = new BigDecimal(variant.price());
        } catch (NumberFormatException e) {
            return null;
        }
        if (price.signum() <= 0) {
            return null;
        }

        String gtin = firstNonBlank(
                variant.barcode(),
                variant.sku(),
                "shopify-" + domain + "-" + variant.id()
        );

        String title = product.title() == null ? "Produit Shopify" : product.title();
        if (variant.title() != null
                && !variant.title().isBlank()
                && !"Default Title".equalsIgnoreCase(variant.title())) {
            title = title + " — " + variant.title();
        }

        String url = "https://" + domain + "/products/" + product.handle()
                + (variant.id() == null ? "" : "?variant=" + variant.id());

        RawMerchant merchant = new RawMerchant(
                firstNonBlank(store.getName(), domain),
                domain,
                store.getLegalName(),
                store.getSiren(),
                store.getCountry(),
                store.getDomainCreatedAt(),
                store.getRating(),
                store.getReviewCount(),
                store.getAcceptsCard(),
                store.getAcceptsPaypal(),
                store.getWireOnly(),
                store.getReturnDays(),
                store.getHasCgv(),
                store.getHasContactPage(),
                store.getIncidents()
        );

        return new RawOffer(
                "shopify:" + domain + ":" + variant.id(),
                gtin,
                title,
                product.vendor(),
                mapCategory(product.productType(), title),
                stripHtml(product.bodyHtml()),
                merchant,
                price,
                null,
                BigDecimal.ZERO,
                currency,
                url,
                variant.available(),
                null,
                null
        );
    }

    private String mapCategory(String productType, String title) {
        String haystack = ((productType == null ? "" : productType) + " "
                + (title == null ? "" : title)).toLowerCase(Locale.ROOT);

        if (containsAny(haystack, "console", "gaming", "jeu vidéo", "game", "manette")) {
            return "Gaming";
        }
        if (containsAny(haystack, "casque", "écouteur", "audio", "enceinte", "tv", "télé",
                "ordinateur", "laptop", "smartphone", "phone", "camera", "tech", "electronics")) {
            return "High-Tech";
        }
        if (containsAny(haystack, "livre", "book", "roman", "bd", "manga")) {
            return "Livres";
        }
        if (containsAny(haystack, "sport", "yoga", "fitness", "vélo", "running", "gym")) {
            return "Sport";
        }
        if (containsAny(haystack, "maison", "cuisine", "meuble", "café", "jardin", "home", "kitchen")) {
            return "Maison";
        }
        return "Divers";
    }

    private boolean containsAny(String haystack, String... needles) {
        for (String needle : needles) {
            if (haystack.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private String stripHtml(String html) {
        if (html == null) {
            return null;
        }
        String text = html.replaceAll("<[^>]+>", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return text.length() <= 1000 ? text : text.substring(0, 1000);
    }

    private String normalizeDomain(String value) {
        if (value == null) {
            return "";
        }
        String domain = value.trim().toLowerCase(Locale.ROOT)
                .replaceFirst("^https?://", "");
        int slash = domain.indexOf('/');
        return slash >= 0 ? domain.substring(0, slash) : domain;
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    record ShopifyFeed(List<ShopifyProduct> products) {
    }

    record ShopifyProduct(
            Long id,
            String title,
            String handle,
            @JsonProperty("body_html") String bodyHtml,
            String vendor,
            @JsonProperty("product_type") String productType,
            List<ShopifyVariant> variants
    ) {
    }

    record ShopifyVariant(
            Long id,
            String title,
            String price,
            @JsonProperty("compare_at_price") String compareAtPrice,
            Boolean available,
            String sku,
            String barcode
    ) {
    }
}
