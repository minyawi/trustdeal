package com.trustdeal.ingest;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ShopifyOfferConnectorTest {

    @Test
    void shouldFetchAndParseShopifyProducts() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        ShopifySourceProperties properties = new ShopifySourceProperties();
        properties.setCurrency("EUR");
        properties.setMaxPages(1);
        properties.setPageSize(10);

        ShopifySourceProperties.Store store = new ShopifySourceProperties.Store();
        store.setDomain("demo.myshopify.com");
        store.setName("Demo Store");
        properties.setStores(List.of(store));

        ShopifyOfferConnector connector = new ShopifyOfferConnector(
                builder,
                properties,
                new ShopifyFeedParser(new ObjectMapper())
        );

        String json = """
                {
                  "products": [
                    {
                      "id": 1,
                      "title": "Tapis de yoga",
                      "handle": "tapis-yoga",
                      "body_html": "<p>Tapis antidérapant.</p>",
                      "vendor": "YogaPro",
                      "product_type": "Sport",
                      "variants": [
                        {
                          "id": 11,
                          "title": "Default Title",
                          "price": "29.90",
                          "available": true,
                          "sku": "Yoga-1",
                          "barcode": "3700000000011"
                        }
                      ]
                    }
                  ]
                }
                """;

        server.expect(requestTo("https://demo.myshopify.com/products.json?limit=10&page=1"))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        List<RawOffer> offers = connector.fetch();

        assertThat(offers).hasSize(1);
        assertThat(offers.get(0).gtin()).isEqualTo("3700000000011");
        assertThat(offers.get(0).category()).isEqualTo("Sport");
        assertThat(offers.get(0).merchant().domain()).isEqualTo("demo.myshopify.com");

        server.verify();
    }

    @Test
    void shouldFailWhenNoStoreIsReachable() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        ShopifySourceProperties properties = new ShopifySourceProperties();
        properties.setMaxPages(1);
        properties.setPageSize(10);

        ShopifySourceProperties.Store store = new ShopifySourceProperties.Store();
        store.setDomain("broken.myshopify.com");
        properties.setStores(List.of(store));

        ShopifyOfferConnector connector = new ShopifyOfferConnector(
                builder,
                properties,
                new ShopifyFeedParser(new ObjectMapper())
        );

        server.expect(requestTo("https://broken.myshopify.com/products.json?limit=10&page=1"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(connector::fetch)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Aucune boutique Shopify joignable");
    }
}
