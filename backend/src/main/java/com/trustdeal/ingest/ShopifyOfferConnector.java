package com.trustdeal.ingest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;

/**
 * Connecteur Shopify gratuit, sans clé API.
 *
 * Il interroge l'endpoint public /products.json de chaque boutique configurée.
 * Certaines boutiques le désactivent : le connecteur journalise l'échec et continue
 * avec les autres boutiques.
 */
@Component
@ConditionalOnProperty(
        prefix = "trustdeal.sources.shopify",
        name = "enabled",
        havingValue = "true"
)
public class ShopifyOfferConnector implements OfferConnector {

    private static final Logger log = LoggerFactory.getLogger(ShopifyOfferConnector.class);

    private final RestClient restClient;
    private final ShopifySourceProperties properties;
    private final ShopifyFeedParser parser;

    public ShopifyOfferConnector(RestClient.Builder builder,
                                 ShopifySourceProperties properties,
                                 ShopifyFeedParser parser) {
        this.restClient = builder.build();
        this.properties = properties;
        this.parser = parser;
    }

    @Override
    public String sourceId() {
        return "shopify";
    }

    @Override
    public List<RawOffer> fetch() {
        List<RawOffer> offers = new ArrayList<>();
        int configuredStores = 0;
        boolean anySuccess = false;

        for (ShopifySourceProperties.Store store : properties.getStores()) {
            if (store.getDomain() == null || store.getDomain().isBlank()) {
                continue;
            }
            configuredStores++;
            if (fetchStore(store, offers)) {
                anySuccess = true;
            }
        }

        if (configuredStores > 0 && !anySuccess) {
            throw new IllegalStateException(
                    "Aucune boutique Shopify joignable parmi " + configuredStores + " configurée(s)");
        }

        return offers;
    }

    private boolean fetchStore(ShopifySourceProperties.Store store, List<RawOffer> offers) {
        String domain = normalizeDomain(store.getDomain());
        boolean success = false;

        for (int page = 1; page <= Math.max(1, properties.getMaxPages()); page++) {
            String url = "https://" + domain + "/products.json"
                    + "?limit=" + Math.max(1, properties.getPageSize())
                    + "&page=" + page;

            try {
                String json = restClient.get()
                        .uri(java.net.URI.create(url))
                        .retrieve()
                        .body(String.class);

                success = true;

                if (json == null || json.isBlank()) {
                    break;
                }

                List<RawOffer> pageOffers = parser.parse(json, store, properties.getCurrency());
                offers.addAll(pageOffers);

                if (pageOffers.isEmpty()) {
                    break;
                }
            } catch (Exception e) {
                log.warn("Shopify {} page {} ignorée : {}", domain, page, e.getMessage());
                break;
            }
        }

        return success;
    }

    private String normalizeDomain(String value) {
        String domain = value.trim().toLowerCase(java.util.Locale.ROOT)
                .replaceFirst("^https?://", "");
        int slash = domain.indexOf('/');
        return slash >= 0 ? domain.substring(0, slash) : domain;
    }
}
