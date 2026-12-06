package com.trustdeal.ingest;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Connecteur de démonstration : lit un flux JSON local au format "affilié".
 *
 * En production, ce même contrat serait implémenté par :
 * - un connecteur HTTP (Awin, CJ, Rakuten, Effiliation, Kwanko…) ;
 * - un parseur XML/CSV selon le format du partenaire ;
 * - un connecteur API marchand (Shopify, WooCommerce, PrestaShop).
 */
@Component
@ConditionalOnProperty(
        prefix = "trustdeal.ingestion",
        name = "demo-feed-enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class DemoAffiliateFeedConnector implements OfferConnector {

    private final ObjectMapper objectMapper;
    private final ResourceLoader resourceLoader;
    private final String feedLocation;

    public DemoAffiliateFeedConnector(ObjectMapper objectMapper,
                                      ResourceLoader resourceLoader,
                                      @Value("${trustdeal.ingestion.demo-feed:classpath:feeds/demo-affiliate.json}")
                                      String feedLocation) {
        this.objectMapper = objectMapper;
        this.resourceLoader = resourceLoader;
        this.feedLocation = feedLocation;
    }

    @Override
    public String sourceId() {
        return "demo-affiliate";
    }

    @Override
    public List<RawOffer> fetch() {
        Resource resource = resourceLoader.getResource(feedLocation);
        try (InputStream input = resource.getInputStream()) {
            FeedPayload payload = objectMapper.readValue(input, FeedPayload.class);
            return payload.offers() == null ? List.of() : payload.offers();
        } catch (IOException e) {
            throw new IllegalStateException("Flux illisible : " + feedLocation, e);
        }
    }
}
