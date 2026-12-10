package com.trustdeal.ingest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

@Component
@ConditionalOnProperty(prefix = "trustdeal.sources.awin.feed-list", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(AwinFeedListProperties.class)
public class AwinFeedListConnector implements OfferConnector {

    private static final Logger log = LoggerFactory.getLogger(AwinFeedListConnector.class);
    private final AwinFeedListProperties properties;
    private final AwinFeedListClient client;
    private final AffiliateFeedParser parser;
    private final RestClient restClient = RestClient.create();

    public AwinFeedListConnector(AwinFeedListProperties properties, AwinFeedListClient client, AffiliateFeedParser parser) {
        this.properties = properties;
        this.client = client;
        this.parser = parser;
    }

    @Override
    public String sourceId() {
        return "awin-feedlist";
    }

    @Override
    public List<RawOffer> fetch() {
        if (properties.getUrl() == null || properties.getUrl().isBlank()) {
            throw new IllegalStateException("trustdeal.sources.awin.feed-list.url manquant");
        }
        List<AwinFeedListEntry> entries = client.fetch(properties.getUrl());
        List<AwinFeedListEntry> selected = client.select(entries, properties);
        log.info("Awin feedList: {} flux trouvés, {} sélectionnés (maxFeeds={})", entries.size(), selected.size(), properties.getMaxFeeds());
        if (selected.isEmpty() && !entries.isEmpty()) {
            entries.stream().limit(3).forEach(e -> log.info("FeedList sample: advertiser={} region={} membership={} lang={} products={} feedId={}",
                    e.advertiserName(), e.primaryRegion(), e.membershipStatus(), e.language(), e.productCount(), e.feedId()));
        }

        List<RawOffer> all = new ArrayList<>();
        for (AwinFeedListEntry entry : selected) {
            try {
                String content = download(entry.url());
                AffiliateFeedProperties.Feed feed = defaultFeed(entry, content);
                List<RawOffer> offers = parser.parse(content, feed);
                log.info("Awin feed {} ({}) : {} offre(s)", entry.feedId(), safe(entry.advertiserName()), offers.size());
                if (offers.isEmpty()) {
                    String header = content.lines().findFirst().orElse("");
                    log.info("Awin feed {} vide, en-tête reçu: {}", entry.feedId(),
                            header.substring(0, Math.min(200, header.length())));
                }
                all.addAll(offers);
            } catch (Exception e) {
                // Ne pas logger l'URL (contient la clé).
                log.warn("Awin feed {} ({}) ignoré: {}", entry.feedId(), safe(entry.advertiserName()), e.toString(), e);
            }
        }
        return all;
    }

    private AffiliateFeedProperties.Feed defaultFeed(AwinFeedListEntry entry, String content) {
        AffiliateFeedProperties.Feed feed = new AffiliateFeedProperties.Feed();
        feed.setId("awin-" + (entry.feedId() == null ? "feed" : entry.feedId()));
        feed.setFormat(AffiliateFeedProperties.Format.CSV);
        feed.setDelimiter(detectDelimiter(content));
        feed.setHasHeader(true);
        feed.setCurrency("EUR");
        feed.setMapping(detectMapping(content));
        if (entry.primaryRegion() != null && !entry.primaryRegion().isBlank()) {
            feed.getMerchant().setCountry(entry.primaryRegion().trim());
        }
        return feed;
    }

    private char detectDelimiter(String content) {
        String header = content.lines().findFirst().orElse("");
        if (header.contains("\t")) return '\t';
        if (header.contains("|")) return '|';
        if (header.contains(";") && !header.contains(",")) return ';';
        return ',';
    }

    private Map<String, String> detectMapping(String content) {
        String header = content.lines().findFirst().orElse("").toLowerCase();
        boolean googleStyle = header.contains("aw_product_id") || header.contains("product_name") || header.contains("search_price");
        boolean modernStyle = header.contains("advertiser_name") && header.contains("aw_deep_link") && header.contains("product_type");
        if (modernStyle || (!googleStyle && header.contains("title") && header.contains("link"))) {
            // Format Google/Awin moderne (comme feed Simbye)
            return Map.ofEntries(
                    Map.entry("externalId", "id"),
                    Map.entry("gtin", "gtin"),
                    Map.entry("title", "title"),
                    Map.entry("brand", "brand"),
                    Map.entry("category", "product_type"),
                    Map.entry("description", "description"),
                    Map.entry("price", "price"),
                    Map.entry("listPrice", "price"),
                    Map.entry("salePrice", "sale_price"),
                    Map.entry("shipping", "shipping"),
                    Map.entry("currency", "currency"),
                    Map.entry("url", "aw_deep_link"),
                    Map.entry("inStock", "availability"),
                    Map.entry("merchantName", "advertiser_name"),
                    Map.entry("merchantDomain", "link"),
                    Map.entry("imageUrl", "image_link")
            );
        }
        // Format Awin "create-a-feed" classique.
        // rrp_price = prix TTC éco-participation incluse (prix réel/buybox sur 123pneus),
        // search_price = prix de base hors éco-participation. On affiche le prix réel.
        // On ne mappe PAS rrp_price comme "prix barré" : ce n'est pas une promo.
        return Map.ofEntries(
                Map.entry("externalId", "aw_product_id"),
                Map.entry("gtin", "ean"),
                Map.entry("title", "product_name"),
                Map.entry("brand", "brand_name"),
                Map.entry("category", "merchant_category"),
                Map.entry("description", "description"),
                Map.entry("price", "rrp_price"),
                Map.entry("shipping", "delivery_cost"),
                Map.entry("currency", "currency"),
                Map.entry("url", "aw_deep_link"),
                Map.entry("inStock", "in_stock"),
                Map.entry("merchantName", "merchant_name"),
                Map.entry("merchantDomain", "merchant_deep_link"),
                Map.entry("imageUrl", "merchant_image_url")
        );
    }

    private String download(String url) {
        // URI.create : passer une URI déjà construite évite que Spring ré-encode
        // les %2C de l'URL Awin (delimiter/columns) et renvoie un flux vide.
        byte[] bytes = restClient.get()
                .uri(URI.create(url))
                .header(HttpHeaders.USER_AGENT, "TrustDeal/0.1 (Awin datafeed)")
                .retrieve()
                .body(byte[].class);
        if (bytes == null || bytes.length == 0) {
            throw new IllegalStateException("Réponse vide");
        }
        byte[] content = bytes;
        if (isGzip(bytes) || url.toLowerCase().endsWith(".gz")) {
            try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
                content = gzip.readAllBytes();
            } catch (IOException e) {
                throw new IllegalStateException("Flux gzip illisible", e);
            }
        }
        String text = new String(content, StandardCharsets.UTF_8);
        log.debug("Awin feed téléchargé: {} octets compressés, {} caractères décompressés", bytes.length, text.length());
        return text;
    }

    private boolean isGzip(byte[] bytes) {
        return bytes != null && bytes.length >= 2 && bytes[0] == (byte) 0x1f && bytes[1] == (byte) 0x8b;
    }

    private String safe(String v) { return v == null ? "?" : v; }
}
