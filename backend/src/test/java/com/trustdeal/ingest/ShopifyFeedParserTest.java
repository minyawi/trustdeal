package com.trustdeal.ingest;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ShopifyFeedParserTest {

    private final ShopifyFeedParser parser = new ShopifyFeedParser(new ObjectMapper());

    @Test
    void shouldMapProductsAndVariantsToRawOffers() {
        ShopifySourceProperties.Store store = new ShopifySourceProperties.Store();
        store.setDomain("demo.myshopify.com");
        store.setName("Demo Store");
        store.setCountry("FR");
        store.setLegalName("Demo Store SAS");
        store.setSiren("12345678900012");
        store.setDomainCreatedAt(LocalDate.of(2020, 1, 15));
        store.setRating(4.5);
        store.setReviewCount(320);
        store.setAcceptsCard(true);
        store.setAcceptsPaypal(true);
        store.setReturnDays(30);
        store.setHasCgv(true);
        store.setHasContactPage(true);
        store.setIncidents(0);

        String json = """
                {
                  "products": [
                    {
                      "id": 1,
                      "title": "Casque Bluetooth",
                      "handle": "casque-bluetooth",
                      "body_html": "<p>Très bon <b>casque</b> à réduction de bruit.</p>",
                      "vendor": "AudioPlus",
                      "product_type": "Electronics",
                      "variants": [
                        {
                          "id": 11,
                          "title": "Noir",
                          "price": "99.90",
                          "compare_at_price": "129.90",
                          "available": true,
                          "sku": "SKU-1",
                          "barcode": "1234567890123"
                        },
                        {
                          "id": 12,
                          "title": "Default Title",
                          "price": "79.90",
                          "available": false,
                          "sku": "SKU-2",
                          "barcode": null
                        }
                      ]
                    }
                  ]
                }
                """;

        List<RawOffer> offers = parser.parse(json, store, "EUR");

        assertThat(offers).hasSize(2);

        RawOffer first = offers.get(0);
        assertThat(first.gtin()).isEqualTo("1234567890123");
        assertThat(first.title()).isEqualTo("Casque Bluetooth — Noir");
        assertThat(first.price()).isEqualByComparingTo("99.90");
        assertThat(first.category()).isEqualTo("High-Tech");
        assertThat(first.description()).isEqualTo("Très bon casque à réduction de bruit.");
        assertThat(first.url())
                .isEqualTo("https://demo.myshopify.com/products/casque-bluetooth?variant=11");
        assertThat(first.merchant().name()).isEqualTo("Demo Store");
        assertThat(first.merchant().legalName()).isEqualTo("Demo Store SAS");
        assertThat(first.inStock()).isTrue();

        RawOffer second = offers.get(1);
        assertThat(second.gtin()).isEqualTo("SKU-2");
        assertThat(second.title()).isEqualTo("Casque Bluetooth");
        assertThat(second.inStock()).isFalse();
    }
}
