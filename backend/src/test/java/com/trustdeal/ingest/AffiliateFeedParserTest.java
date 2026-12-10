package com.trustdeal.ingest;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AffiliateFeedParserTest {

    private final AffiliateFeedParser parser = new AffiliateFeedParser();

    @Test
    void shouldParseCsvWithMappingAndQuotedFields() {
        AffiliateFeedProperties.Feed feed = new AffiliateFeedProperties.Feed();
        feed.setId("test-csv");
        feed.setFormat(AffiliateFeedProperties.Format.CSV);
        feed.setDelimiter(';');
        feed.setHasHeader(true);
        feed.setCurrency("EUR");
        feed.setMapping(Map.ofEntries(
                Map.entry("externalId", "ean"),
                Map.entry("gtin", "ean"),
                Map.entry("title", "product_name"),
                Map.entry("brand", "brand_name"),
                Map.entry("category", "merchant_category"),
                Map.entry("description", "description"),
                Map.entry("price", "search_price"),
                Map.entry("shipping", "delivery_cost"),
                Map.entry("currency", "currency"),
                Map.entry("url", "aw_deep_link"),
                Map.entry("inStock", "in_stock"),
                Map.entry("couponCode", "voucher_code"),
                Map.entry("merchantName", "merchant_name"),
                Map.entry("merchantDomain", "merchant_domain"),
                Map.entry("merchantCountry", "country")
        ));

        String csv = """
                ean;product_name;brand_name;merchant_category;search_price;delivery_cost;currency;aw_deep_link;in_stock;merchant_name;merchant_domain;country;voucher_code;description
                "3700000000011";"Tapis de yoga, premium";YogaPro;Sport;"29,90";"4,90";EUR;https://yogapro.example/tapis;1;YogaPro;yogapro.example;FR;YOGA10;"<p>Tapis <b>antidérapant</b>.</p>"
                3700000000028;Haltères 10 kg;IronGym;Sport;49.00;0;EUR;https://irongym.example/halteres;oui;IronGym;irongym.example;FR;;<p>Paire d'haltères.</p>
                """;

        List<RawOffer> offers = parser.parse(csv, feed);

        assertThat(offers).hasSize(2);

        RawOffer first = offers.get(0);
        assertThat(first.gtin()).isEqualTo("3700000000011");
        assertThat(first.title()).isEqualTo("Tapis de yoga, premium");
        assertThat(first.brand()).isEqualTo("YogaPro");
        assertThat(first.category()).isEqualTo("Sport");
        assertThat(first.price()).isEqualByComparingTo("29.90");
        assertThat(first.shipping()).isEqualByComparingTo("4.90");
        assertThat(first.currency()).isEqualTo("EUR");
        assertThat(first.url()).isEqualTo("https://yogapro.example/tapis");
        assertThat(first.inStock()).isTrue();
        assertThat(first.couponCode()).isEqualTo("YOGA10");
        assertThat(first.description()).isEqualTo("Tapis antidérapant.");
        assertThat(first.merchant().name()).isEqualTo("YogaPro");
        assertThat(first.merchant().domain()).isEqualTo("yogapro.example");
        assertThat(first.merchant().country()).isEqualTo("FR");

        RawOffer second = offers.get(1);
        assertThat(second.price()).isEqualByComparingTo("49.00");
        assertThat(second.shipping()).isEqualByComparingTo("0");
        assertThat(second.inStock()).isTrue();
        assertThat(second.couponCode()).isNull();
    }

    @Test
    void shouldKeepInvalidRowsSoTheyCanBeCounted() {
        AffiliateFeedProperties.Feed feed = new AffiliateFeedProperties.Feed();
        feed.setFormat(AffiliateFeedProperties.Format.CSV);
        feed.setDelimiter(';');

        String csv = """
                gtin;title;price;url;merchantDomain
                123;Produit valide;10,00;https://shop.example/p;shop.example
                456;Produit sans prix;;https://shop.example/q;shop.example
                """;

        List<RawOffer> offers = parser.parse(csv, feed);

        assertThat(offers).hasSize(2);
        assertThat(offers.get(0).price()).isEqualByComparingTo("10.00");
        assertThat(offers.get(1).price()).isNull();
    }

    @Test
    void shouldParseXmlWithNestedMerchant() {
        AffiliateFeedProperties.Feed feed = new AffiliateFeedProperties.Feed();
        feed.setId("test-xml");
        feed.setFormat(AffiliateFeedProperties.Format.XML);
        feed.setRecordTag("product");
        feed.setCurrency("EUR");
        feed.setMapping(Map.ofEntries(
                Map.entry("externalId", "id"),
                Map.entry("gtin", "gtin"),
                Map.entry("title", "name"),
                Map.entry("brand", "brand"),
                Map.entry("category", "category"),
                Map.entry("price", "price"),
                Map.entry("shipping", "shipping"),
                Map.entry("url", "url"),
                Map.entry("inStock", "availability"),
                Map.entry("merchantName", "merchant/name"),
                Map.entry("merchantDomain", "merchant/domain"),
                Map.entry("merchantCountry", "merchant/country")
        ));

        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <catalog>
                  <product>
                    <id>x1</id>
                    <gtin>4548736132657</gtin>
                    <name>Casque Sony WH-1000XM5</name>
                    <brand>Sony</brand>
                    <category>Electronics</category>
                    <price>349,00 EUR</price>
                    <shipping>4.90</shipping>
                    <url>https://audioplus.example/sony</url>
                    <availability>in stock</availability>
                    <merchant>
                      <name>AudioPlus</name>
                      <domain>audioplus.example</domain>
                      <country>FR</country>
                    </merchant>
                  </product>
                </catalog>
                """;

        List<RawOffer> offers = parser.parse(xml, feed);

        assertThat(offers).hasSize(1);
        RawOffer offer = offers.get(0);
        assertThat(offer.gtin()).isEqualTo("4548736132657");
        assertThat(offer.title()).isEqualTo("Casque Sony WH-1000XM5");
        assertThat(offer.category()).isEqualTo("High-Tech");
        assertThat(offer.price()).isEqualByComparingTo("349.00");
        assertThat(offer.shipping()).isEqualByComparingTo("4.90");
        assertThat(offer.inStock()).isTrue();
        assertThat(offer.merchant().name()).isEqualTo("AudioPlus");
        assertThat(offer.merchant().domain()).isEqualTo("audioplus.example");
        assertThat(offer.merchant().country()).isEqualTo("FR");
    }

    @Test
    void shouldParseEuropeanMoneyFormats() {
        assertThat(parser.parseMoney("1.234,56 €")).isEqualByComparingTo("1234.56");
        assertThat(parser.parseMoney("1,234.56 USD")).isEqualByComparingTo("1234.56");
        assertThat(parser.parseMoney("12,90")).isEqualByComparingTo("12.90");
        assertThat(parser.parseMoney("1.234")).isEqualByComparingTo("1234");
        assertThat(parser.parseMoney("49.00")).isEqualByComparingTo("49.00");
        assertThat(parser.parseMoney("")).isNull();
        assertThat(parser.parseMoney("gratuit")).isNull();
    }

    @Test
    void shouldHandleQuotedNewlinesAndEscapedQuotes() {
        List<List<String>> rows = AffiliateFeedParser.splitCsv(
                "a;b\n\"ligne 1\nligne 2\";\"il a dit \"\"oui\"\"\"\n", ';');

        assertThat(rows).hasSize(2);
        assertThat(rows.get(1).get(0)).isEqualTo("ligne 1\nligne 2");
        assertThat(rows.get(1).get(1)).isEqualTo("il a dit \"oui\"");
    }

    @Test
    void shouldFallbackToExternalIdWhenGtinIsPlaceholder() {
        AffiliateFeedProperties.Feed feed = new AffiliateFeedProperties.Feed();
        feed.setFormat(AffiliateFeedProperties.Format.CSV);
        feed.setDelimiter(';');
        feed.setCurrency("EUR");
        feed.setMapping(Map.ofEntries(
                Map.entry("externalId", "aw_product_id"),
                Map.entry("gtin", "ean"),
                Map.entry("title", "product_name"),
                Map.entry("price", "search_price"),
                Map.entry("url", "aw_deep_link"),
                Map.entry("merchantDomain", "merchant_domain")
        ));

        String csv = """
                aw_product_id;ean;product_name;search_price;aw_deep_link;merchant_domain
                111;XXXXXXXXXXXXX;Pneu A;65,03;https://shop.example/a;shop.example
                222;0000000000000;Pneu B;70,00;https://shop.example/b;shop.example
                333;3700000000011;Pneu C;80,00;https://shop.example/c;shop.example
                """;

        List<RawOffer> offers = parser.parse(csv, feed);

        assertThat(offers).hasSize(3);
        assertThat(offers.get(0).gtin()).isEqualTo("111");
        assertThat(offers.get(1).gtin()).isEqualTo("222");
        assertThat(offers.get(2).gtin()).isEqualTo("3700000000011");
    }
}
