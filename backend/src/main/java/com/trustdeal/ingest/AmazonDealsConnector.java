package com.trustdeal.ingest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Component
@ConditionalOnProperty(prefix = "trustdeal.sources.amazon", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(AmazonDealsProperties.class)
public class AmazonDealsConnector implements OfferConnector {

    private static final Logger log = LoggerFactory.getLogger(AmazonDealsConnector.class);

    private final AmazonDealsProperties properties;
    private final ObjectMapper mapper;
    private final RestClient restClient = RestClient.create();

    public AmazonDealsConnector(AmazonDealsProperties properties, ObjectMapper mapper) {
        this.properties = properties;
        this.mapper = mapper;
    }

    @Override
    public String sourceId() {
        return "serpapi-amazon";
    }

    @Override
    public List<RawOffer> fetch() {
        String apiKey = resolveApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Clé SerpApi manquante (SERPAPI_API_KEY)");
        }

        List<RawOffer> offers = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String query : properties.getQueries()) {
            if (query == null || query.isBlank()) continue;
            try {
                List<RawOffer> found = search(query.trim(), apiKey);
                for (RawOffer o : found) {
                    if (!isRealPromo(o)) continue;
                    String key = dedupeKey(o);
                    if (seen.add(key)) offers.add(o);
                }
                log.info("Amazon '{}' : {} offre(s)", query, found.size());
            } catch (Exception e) {
                log.warn("Recherche Amazon échouée pour '{}': {}", query, e.toString());
            }
        }
        log.info("Amazon: {} offre(s) total (promo uniquement)", offers.size());
        return offers;
    }

    private List<RawOffer> search(String query, String apiKey) throws Exception {
        StringBuilder url = new StringBuilder("https://serpapi.com/search.json?engine=amazon")
                .append("&k=").append(URLEncoder.encode(query, StandardCharsets.UTF_8))
                .append("&amazon_domain=").append(enc(properties.getDomain()))
                .append("&language=fr_FR")
                .append("&api_key=").append(enc(apiKey));
        String response = restClient.get().uri(URI.create(url.toString())).retrieve().body(String.class);
        JsonNode root = mapper.readTree(response);

        List<RawOffer> offers = new ArrayList<>();
        collectResults(root.path("organic_results"), offers);
        collectResults(root.path("product_results"), offers); // parfois objet/array
        // certains champs alternatifs
        if (offers.isEmpty()) collectResults(root.path("results"), offers);
        return offers;
    }

    private void collectResults(JsonNode arr, List<RawOffer> offers) {
        if (arr == null || arr.isMissingNode() || arr.isNull()) return;
        if (arr.isObject()) {
            RawOffer o = toOffer(arr);
            if (o != null) offers.add(o);
            return;
        }
        if (!arr.isArray()) return;
        for (JsonNode item : arr) {
            RawOffer o = toOffer(item);
            if (o != null) offers.add(o);
            if (offers.size() >= properties.getMaxResultsPerQuery()) break;
        }
    }

    private RawOffer toOffer(JsonNode item) {
        String title = text(item, "title");
        if (title == null || title.isBlank()) return null;

        String link = firstNonBlank(text(item, "link"), text(item, "product_link"));
        String asin = text(item, "asin");
        if ((link == null || link.isBlank()) && asin != null) {
            link = "https://www." + properties.getDomain() + "/dp/" + asin;
        }
        if (link == null || link.isBlank()) return null;

        BigDecimal price = firstNonNull(
                toBigDecimal(item.get("extracted_price")),
                parseMoney(text(item, "price")),
                parseMoney(nestedText(item, "price", "raw")));
        BigDecimal oldPrice = firstNonNull(
                toBigDecimal(item.get("extracted_old_price")),
                parseMoney(text(item, "old_price")),
                parseMoney(nestedText(item, "old_price", "raw")));
        if (oldPrice != null && price != null && oldPrice.compareTo(price) <= 0) oldPrice = null;
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) return null;

        String image = text(item, "thumbnail");
        String rating = text(item, "rating");
        String reviews = text(item, "reviews");
        String badge = text(item, "badge");

        StringBuilder desc = new StringBuilder("Offre Amazon");
        if (badge != null && !badge.isBlank()) desc.append(" • ").append(badge);
        if (rating != null && !rating.isBlank()) desc.append(" • Note ").append(rating).append("/5");
        if (reviews != null && !reviews.isBlank()) desc.append(" (").append(reviews).append(" avis)");
        desc.append(".");

        String category = classifyCategory(title);
        String hotLevel = classifyHotLevel(price, oldPrice);
        String externalId = asin != null ? "amz-" + asin : "amz-" + Integer.toHexString((link + "|" + title).hashCode());

        RawMerchant merchant = new RawMerchant(
                "Amazon", properties.getDomain(), "Amazon", null, "FR", null,
                null, null, true, true, false, 30, true, true, 0
        );

        return new RawOffer(
                externalId,
                asin != null ? asin : externalId,
                truncate(title, 255),
                null,
                category,
                truncate(desc.toString(), 1000),
                merchant,
                price,
                oldPrice,
                BigDecimal.ZERO,
                "EUR",
                link,
                null,
                null,
                image,
                hotLevel,
                true,
                null
        );
    }

    private String classifyCategory(String text) {
        String t = text == null ? "" : text.toLowerCase(Locale.ROOT);
        if (containsAny(t, "smartphone", "iphone", "samsung", "ecouteur", "casque", "pc", "ordinateur", "tv", "écran", "ecran", "tablette", "montre", "console", "ssd", "echo", "alexa", "enceinte", "camera", "caméra", "drone", "imprimante")) return "High-Tech";
        if (containsAny(t, "aspirateur", "robot", "cafe", "cafetière", "airfryer", "cuisine", "matelas", "lampe", "électroménager", "friteuse", "lave", "four", "micro-ondes", "réfrigérateur", "climatiseur", "ventilateur")) return "Maison";
        if (containsAny(t, "basket", "sneaker", "nike", "adidas", "manteau", "veste", "chaussure", "sac", "vêtement", "jean", "robe", "legging", "t-shirt")) return "Mode";
        if (containsAny(t, "parfum", "crème", "serum", "sérum", "maquillage", "rasoir", "hyaluron")) return "Beauté & Santé";
        if (containsAny(t, "vélo", "running", "fitness", "musculation", "sport", "tapis de course")) return "Sport";
        if (containsAny(t, "valise", "bagage", "voyage")) return "Voyage";
        if (containsAny(t, "jouet", "lego", "poupon", "bébé", "couches")) return "Enfants";
        if (containsAny(t, "croquette", "chien", "chat", "animal")) return "Animaux";
        if (containsAny(t, "jardin", "tondeuse", "perceuse", "bricolage", "outil")) return "Jardin & Bricolage";
        if (containsAny(t, "courses", "supermarché", "supermarche", "alimentaire", "boisson", "lessive", "épicerie")) return "Alimentation";
        return "Divers";
    }

    private String classifyHotLevel(BigDecimal price, BigDecimal oldPrice) {
        if (price == null || oldPrice == null || price.compareTo(BigDecimal.ZERO) <= 0 || oldPrice.compareTo(price) <= 0) return null;
        BigDecimal pct = oldPrice.subtract(price).multiply(new BigDecimal("100")).divide(oldPrice, 2, RoundingMode.HALF_UP);
        if (pct.compareTo(new BigDecimal("40")) >= 0) return "SUPER_HOT";
        if (pct.compareTo(new BigDecimal("20")) >= 0) return "HOT";
        return null;
    }

    private boolean containsAny(String haystack, String... needles) {
        for (String n : needles) if (haystack.contains(n)) return true;
        return false;
    }

    private String resolveApiKey() {
        String key = properties.getApiKey();
        if (key != null && !key.isBlank()) return key.trim();
        key = getenv("SERPAPI_API_KEY");
        if (key != null && !key.isBlank()) return key.trim();
        key = getenv("SERPER_API_KEY");
        if (key != null && !key.isBlank()) return key.trim();
        key = getenv("GOOGLE_DEALS_API_KEY");
        if (key != null && !key.isBlank()) return key.trim();
        return null;
    }

    private String getenv(String name) { try { return System.getenv(name); } catch (Exception e) { return null; } }

    private String text(JsonNode node, String field) {
        if (node == null) return null;
        JsonNode v = node.get(field);
        if (v == null || v.isNull() || v.isMissingNode()) return null;
        String s = v.asText();
        return (s == null || s.isBlank() || "null".equals(s)) ? null : s.trim();
    }

    private String nestedText(JsonNode node, String obj, String field) {
        if (node == null) return null;
        JsonNode o = node.get(obj);
        return o == null ? null : text(o, field);
    }

    private BigDecimal toBigDecimal(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) return null;
        if (node.isNumber()) return node.decimalValue();
        return parseMoney(node.asText());
    }

    private BigDecimal parseMoney(String value) {
        if (value == null) return null;
        String v = value.replace('\u00A0', ' ').replaceAll("[^0-9,.-]", "").trim();
        if (v.isBlank()) return null;
        if (v.contains(",") && v.contains(".")) {
            if (v.lastIndexOf(',') > v.lastIndexOf('.')) v = v.replace(".", "").replace(',', '.');
            else v = v.replace(",", "");
        } else if (v.contains(",")) v = v.replace(',', '.');
        try { return new BigDecimal(v); } catch (Exception e) { return null; }
    }

    private BigDecimal firstNonNull(BigDecimal... values) {
        if (values == null) return null;
        for (BigDecimal v : values) if (v != null) return v;
        return null;
    }

    private String firstNonBlank(String... values) {
        if (values == null) return null;
        for (String v : values) if (v != null && !v.isBlank()) return v;
        return null;
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }

    private String enc(String v) { return URLEncoder.encode(v == null ? "" : v, StandardCharsets.UTF_8); }

    private boolean isRealPromo(RawOffer o) {
        if (o == null) return false;
        if (o.hotLevel() != null) return true;
        if (o.listPrice() != null && o.price() != null && o.listPrice().compareTo(o.price()) > 0) {
            BigDecimal pct = o.listPrice().subtract(o.price())
                    .multiply(new BigDecimal("100"))
                    .divide(o.listPrice(), 2, RoundingMode.HALF_UP);
            return pct.compareTo(new BigDecimal("10")) >= 0;
        }
        return false;
    }

    private String dedupeKey(RawOffer o) {
        String title = o.title() == null ? "" : o.title().toLowerCase(Locale.ROOT);
        // supprime variantes bundle/couleur pour fusionner le même produit
        title = title.replaceAll("\\+.*$", " ");
        title = title.replaceAll("\\b(avec|bundle|pack|kit|lot de|version|nouvelle génération|nouvelle generation)\\b.*$", " ");
        title = title.replaceAll("\\b(noir|blanc|bleu|rouge|vert|gris|graphite|glacier|anthracite|silver|gold|midnight|starlight)\\b", " ");
        title = title.replaceAll("\\([^)]*\\)", " ");
        title = title.replaceAll("[^a-z0-9àâçéèêëîïôûùüÿñæœ ]", " ").replaceAll("\\s+", " ").trim();
        if (title.length() > 45) title = title.substring(0, 45);
        String merchant = o.merchant() == null ? "" : String.valueOf(o.merchant().domain());
        return merchant + "|" + title;
    }
}
