package com.trustdeal.ingest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

/**
 * Connecteur générique de flux affilié CSV/XML.
 *
 * Il lit un ou plusieurs flux (URL, classpath ou fichier), applique le mapping
 * configuré et produit des {@link RawOffer}. Un flux en échec est journalisé et
 * n'empêche pas les autres de fonctionner ; si aucun flux n'est lisible, la
 * collecte est marquée en échec.
 *
 * Désactivé par défaut : activez-le avec
 * {@code trustdeal.sources.affiliate.enabled=true}.
 */
@Component
@ConditionalOnProperty(
        prefix = "trustdeal.sources.affiliate",
        name = "enabled",
        havingValue = "true"
)
public class AffiliateFeedConnector implements OfferConnector {

    private static final Logger log = LoggerFactory.getLogger(AffiliateFeedConnector.class);

    private final RestClient restClient;
    private final ResourceLoader resourceLoader;
    private final AffiliateFeedProperties properties;
    private final AffiliateFeedParser parser;

    public AffiliateFeedConnector(RestClient.Builder builder,
                                  ResourceLoader resourceLoader,
                                  AffiliateFeedProperties properties,
                                  AffiliateFeedParser parser) {
        this.restClient = builder.build();
        this.resourceLoader = resourceLoader;
        this.properties = properties;
        this.parser = parser;
    }

    @Override
    public String sourceId() {
        return "affiliate";
    }

    @Override
    public List<RawOffer> fetch() {
        List<RawOffer> offers = new ArrayList<>();
        int configured = 0;
        boolean anySuccess = false;

        for (AffiliateFeedProperties.Feed feed : properties.getFeeds()) {
            if (feed.getLocation() == null || feed.getLocation().isBlank()) {
                continue;
            }
            configured++;

            try {
                String content = load(feed);
                List<RawOffer> feedOffers = parser.parse(content, feed);
                offers.addAll(feedOffers);
                anySuccess = true;
                log.info("Flux affilié {} : {} offre(s) lue(s)",
                        feedId(feed), feedOffers.size());
            } catch (Exception e) {
                log.warn("Flux affilié {} ignoré : {}", feedId(feed), e.getMessage());
            }
        }

        if (configured > 0 && !anySuccess) {
            throw new IllegalStateException(
                    "Aucun flux affilié lisible parmi " + configured + " configuré(s)");
        }

        return offers;
    }

    private String load(AffiliateFeedProperties.Feed feed) {
        String location = feed.getLocation().trim();
        Charset charset = charset(feed);

        if (location.startsWith("http://") || location.startsWith("https://")) {
            byte[] bytes = restClient.get()
                    .uri(java.net.URI.create(location))
                    .header(HttpHeaders.USER_AGENT, "TrustDeal/0.1 (flux affilié)")
                    .retrieve()
                    .body(byte[].class);

            if (bytes == null || bytes.length == 0) {
                throw new IllegalStateException("Réponse vide");
            }
            return decode(bytes, charset, location);
        }

        Resource resource = resourceLoader.getResource(location);
        try (InputStream input = resource.getInputStream()) {
            byte[] bytes = input.readAllBytes();
            return decode(bytes, charset, location);
        } catch (IOException e) {
            throw new IllegalStateException("Ressource illisible : " + location, e);
        }
    }

    private String decode(byte[] bytes, Charset charset, String location) {
        byte[] content = bytes;
        if (isGzip(bytes) || location.toLowerCase().endsWith(".gz")) {
            try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
                content = gzip.readAllBytes();
            } catch (IOException e) {
                throw new IllegalStateException("Flux gzip illisible : " + location, e);
            }
        }
        return new String(content, charset);
    }

    private boolean isGzip(byte[] bytes) {
        return bytes != null && bytes.length >= 2 && bytes[0] == (byte) 0x1f && bytes[1] == (byte) 0x8b;
    }

    private Charset charset(AffiliateFeedProperties.Feed feed) {
        try {
            return Charset.forName(feed.getCharset() == null ? "UTF-8" : feed.getCharset());
        } catch (Exception e) {
            return StandardCharsets.UTF_8;
        }
    }

    private String feedId(AffiliateFeedProperties.Feed feed) {
        if (feed.getId() != null && !feed.getId().isBlank()) {
            return feed.getId();
        }
        return feed.getLocation();
    }
}
