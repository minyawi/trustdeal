package com.trustdeal.ingest;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AffiliateFeedConnectorTest {

    @Test
    void shouldFetchAndParseHttpCsvFeed() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AffiliateFeedProperties properties = new AffiliateFeedProperties();
        AffiliateFeedProperties.Feed feed = new AffiliateFeedProperties.Feed();
        feed.setId("awin-test");
        feed.setFormat(AffiliateFeedProperties.Format.CSV);
        feed.setLocation("https://feed.example/awin.csv");
        feed.setDelimiter(';');
        feed.setMapping(Map.of(
                "gtin", "ean",
                "title", "product_name",
                "price", "search_price",
                "url", "aw_deep_link",
                "merchantDomain", "merchant_domain"
        ));
        properties.setFeeds(List.of(feed));

        AffiliateFeedConnector connector = new AffiliateFeedConnector(
                builder,
                new DefaultResourceLoader(),
                properties,
                new AffiliateFeedParser()
        );

        String csv = """
                ean;product_name;search_price;aw_deep_link;merchant_domain
                3700000000011;Tapis de yoga;29,90;https://yogapro.example/tapis;yogapro.example
                """;

        server.expect(requestTo("https://feed.example/awin.csv"))
                .andExpect(header("User-Agent", "TrustDeal/0.1 (flux affilié)"))
                .andRespond(withSuccess(csv, MediaType.TEXT_PLAIN));

        List<RawOffer> offers = connector.fetch();

        assertThat(offers).hasSize(1);
        assertThat(offers.get(0).gtin()).isEqualTo("3700000000011");
        assertThat(offers.get(0).price()).isEqualByComparingTo("29.90");
        assertThat(offers.get(0).merchant().domain()).isEqualTo("yogapro.example");
        server.verify();
    }

    @Test
    void shouldFailWhenNoFeedIsReachable() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AffiliateFeedProperties properties = new AffiliateFeedProperties();
        AffiliateFeedProperties.Feed feed = new AffiliateFeedProperties.Feed();
        feed.setId("broken");
        feed.setFormat(AffiliateFeedProperties.Format.CSV);
        feed.setLocation("https://feed.example/broken.csv");
        properties.setFeeds(List.of(feed));

        AffiliateFeedConnector connector = new AffiliateFeedConnector(
                builder,
                new DefaultResourceLoader(),
                properties,
                new AffiliateFeedParser()
        );

        server.expect(requestTo("https://feed.example/broken.csv"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(connector::fetch)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Aucun flux affilié lisible");
    }

    @Test
    void shouldReadClasspathFeed() {
        AffiliateFeedProperties properties = new AffiliateFeedProperties();
        AffiliateFeedProperties.Feed feed = new AffiliateFeedProperties.Feed();
        feed.setId("classpath");
        feed.setFormat(AffiliateFeedProperties.Format.CSV);
        feed.setLocation("classpath:feeds/affiliate-test.csv");
        feed.setDelimiter(';');
        feed.setMapping(Map.ofEntries(
                Map.entry("externalId", "external_id"),
                Map.entry("gtin", "ean"),
                Map.entry("title", "name"),
                Map.entry("brand", "brand"),
                Map.entry("category", "category"),
                Map.entry("price", "price"),
                Map.entry("shipping", "shipping"),
                Map.entry("url", "url"),
                Map.entry("inStock", "stock"),
                Map.entry("merchantName", "merchant_name"),
                Map.entry("merchantDomain", "merchant_domain"),
                Map.entry("merchantCountry", "merchant_country")
        ));
        properties.setFeeds(List.of(feed));

        AffiliateFeedConnector connector = new AffiliateFeedConnector(
                RestClient.builder(),
                new DefaultResourceLoader(),
                properties,
                new AffiliateFeedParser()
        );

        List<RawOffer> offers = connector.fetch();

        assertThat(offers).hasSize(2);
        assertThat(offers.get(0).title()).isEqualTo("Tapis de yoga premium");
    }
}
