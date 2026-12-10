package com.trustdeal.ingest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Connecteur Awin Promotions (API officielle).
 *
 * Récupère les promotions/vouchers actifs des marchands approuvés.
 * Note: les promotions n'ont pas toujours de prix produit ni de GTIN.
 * Elles sont mappées au mieux vers RawOffer; les lignes sans prix exploitable
 * seront ignorées par la validation (comptées comme skipped).
 *
 * Pour des offres produit avec prix/EAN, utiliser le connecteur affiliate (flux datafeed Awin CSV/XML).
 */
@Component
@ConditionalOnProperty(prefix = "trustdeal.sources.awin", name = "enabled", havingValue = "true")
public class AwinPromotionConnector implements OfferConnector {

    private static final Logger log = LoggerFactory.getLogger(AwinPromotionConnector.class);

    private final RestClient restClient;
    private final AwinPromotionProperties properties;
    private final ObjectMapper objectMapper;

    public AwinPromotionConnector(RestClient.Builder builder,
                                  AwinPromotionProperties properties,
                                  ObjectMapper objectMapper) {
        this.restClient = builder.build();
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    public String sourceId() {
        return "awin-promotions";
    }

    @Override
    public List<RawOffer> fetch() {
        if (isBlank(properties.getPublisherId()) || isBlank(properties.getApiToken())) {
            throw new IllegalStateException("AWIN_PUBLISHER_ID et AWIN_API_TOKEN sont requis");
        }

        String url = properties.getApiBaseUrl().replaceAll("/$", "")
                + "/publishers/" + properties.getPublisherId().trim() + "/promotions";

        Map<String, Object> body = Map.of(
                "filters", Map.of(
                        "membership", properties.getMembership(),
                        "status", properties.getStatus()
                )
        );

        String response = restClient.post()
                .uri(java.net.URI.create(url))
                .header("Authorization", "Bearer " + properties.getApiToken().trim())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);

        if (response == null || response.isBlank()) {
            return List.of();
        }

        try {
            JsonNode root = objectMapper.readTree(response);
            JsonNode data = root.isArray() ? root : root.path("data");
            if (!data.isArray()) {
                log.warn("Réponse Awin inattendue: pas de tableau data");
                return List.of();
            }

            List<RawOffer> offers = new ArrayList<>();
            for (JsonNode promo : data) {
                RawOffer offer = toOffer(promo);
                if (offer != null) {
                    offers.add(offer);
                }
            }
            return offers;
        } catch (Exception e) {
            throw new IllegalStateException("Réponse Awin illisible: " + e.getMessage(), e);
        }
    }

    private RawOffer toOffer(JsonNode promo) {
        String promotionId = text(promo, "promotionId");
        String title = firstNonBlank(text(promo, "title"), text(promo, "description"));
        String description = text(promo, "description");
        String url = firstNonBlank(text(promo, "urlTracking"), text(promo, "url"));
        String advertiser = firstNonBlank(text(promo.path("advertiser"), "name"), text(promo, "advertiserName"));
        String advertiserId = firstNonBlank(text(promo.path("advertiser"), "id"), text(promo, "advertiserId"));
        String voucherCode = firstNonBlank(text(promo.path("voucher"), "code"), text(promo, "voucherCode"));

        // Awin promotions n'ont généralement pas de prix produit/GTIN.
        // On mappe au mieux: GTIN synthétique stable, prix inconnu => sera ignoré par validation.
        String gtin = promotionId == null ? null : "AWIN-PROMO-" + promotionId;
        BigDecimal price = parseMoney(firstNonBlank(text(promo, "price"), text(promo.path("voucher"), "minSpend")));

        String domain = domainFromUrl(url);
        if (domain == null && advertiser != null) {
            domain = slugDomain(advertiser);
        }

        RawMerchant merchant = new RawMerchant(
                advertiser,
                domain,
                advertiser,
                null,
                "FR",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );

        String category = "Divers";
        String imageUrl = null; // Promotions API ne fournit pas d'image produit; enrichissement possible via OG/logo.
        return new RawOffer(
                promotionId == null ? null : "awin-promo-" + promotionId,
                gtin,
                title,
                advertiser,
                category,
                description,
                merchant,
                price,
                null,
                BigDecimal.ZERO,
                "EUR",
                url,
                "active".equalsIgnoreCase(text(promo, "status")) ? true : null,
                voucherCode,
                imageUrl
        );
    }

    private String text(JsonNode node, String field) {
        if (node == null || node.isMissingNode()) return null;
        JsonNode v = node.get(field);
        if (v == null || v.isNull() || v.isMissingNode()) return null;
        String s = v.asText();
        return (s == null || s.isBlank() || "null".equals(s)) ? null : s.trim();
    }

    private BigDecimal parseMoney(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            String cleaned = value.replaceAll("[^0-9,.-]", "").replace(',', '.');
            if (cleaned.isBlank()) return null;
            return new BigDecimal(cleaned);
        } catch (Exception e) {
            return null;
        }
    }

    private String domainFromUrl(String url) {
        if (url == null || url.isBlank()) return null;
        try {
            java.net.URI uri = java.net.URI.create(url.trim());
            String host = uri.getHost();
            if (host == null) return null;
            host = host.toLowerCase(Locale.ROOT);
            if (host.startsWith("www.")) host = host.substring(4);
            return host;
        } catch (Exception e) {
            return null;
        }
    }

    private String slugDomain(String name) {
        String slug = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return slug.isBlank() ? null : slug + ".awin";
    }

    private String firstNonBlank(String... values) {
        for (String v : values) if (v != null && !v.isBlank()) return v.trim();
        return null;
    }

    private boolean isBlank(String v) { return v == null || v.isBlank(); }
}
