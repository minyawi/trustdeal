package com.trustdeal.ingest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Récupère des promotions "HOT" à partir de recherches Google (via API SERP),
 * puis visite les pages résultats pour extraire des offres.
 *
 * MVP volontairement simple : extraction heuristique (JSON-LD / meta / texte).
 * L'IA de filtrage peut être branchée ensuite via AiAdvisor/filtre dédié.
 */
@Component
@ConditionalOnProperty(prefix = "trustdeal.sources.google", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(GoogleDealsProperties.class)
public class GoogleDealsConnector implements OfferConnector {

    private static final Logger log = LoggerFactory.getLogger(GoogleDealsConnector.class);

    private record ShoppingCandidate(RawOffer offer, String immersiveApi) {}

    private static final Pattern JSON_LD = Pattern.compile(
            "<script[^>]+type=[\"']application/ld\\+json[\"'][^>]*>(.*?)</script>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern META_PRICE = Pattern.compile(
            "property=[\"']product:price:amount[\"']\\s+content=[\"']([^\"']+)[\"']|content=[\"']([^\"']+)[\"']\\s+property=[\"']product:price:amount[\"']",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern META_CURRENCY = Pattern.compile(
            "property=[\"']product:price:currency[\"']\\s+content=[\"']([^\"']+)[\"']|content=[\"']([^\"']+)[\"']\\s+property=[\"']product:price:currency[\"']",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern OG_TITLE = Pattern.compile(
            "property=[\"']og:title[\"']\\s+content=[\"']([^\"']+)[\"']|content=[\"']([^\"']+)[\"']\\s+property=[\"']og:title[\"']",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern OG_IMAGE = Pattern.compile(
            "property=[\"']og:image[\"']\\s+content=[\"']([^\"']+)[\"']|content=[\"']([^\"']+)[\"']\\s+property=[\"']og:image[\"']",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TITLE_TAG = Pattern.compile("<title[^>]*>(.*?)</title>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern COUPON = Pattern.compile(
            "\\b(?:code\\s*promo|promo\\s*code|coupon|code)\\s*[:#-]?\\s*([A-Z0-9][A-Z0-9-]{3,24})\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PERCENT = Pattern.compile("(-\\s*\\d{1,2}\\s*%|\\d{1,2}\\s*%)");

    private static final Set<String> BLOCKED_DOMAINS = Set.of(
            "google.com", "www.google.com", "google.fr", "www.google.fr",
            "facebook.com", "www.facebook.com", "youtube.com", "www.youtube.com",
            "instagram.com", "www.instagram.com", "tiktok.com", "www.tiktok.com",
            "pinterest.com", "www.pinterest.com"
    );

    private final GoogleDealsProperties properties;
    private final ObjectMapper mapper;
    private final com.trustdeal.ai.AiLinkResolver aiLinkResolver;
    private final RestClient restClient = RestClient.builder()
            .defaultHeader(HttpHeaders.USER_AGENT, "Mozilla/5.0 (compatible; TrustDealBot/0.1; +https://trustdeal.local)")
            .build();

    public GoogleDealsConnector(GoogleDealsProperties properties, ObjectMapper mapper,
                                com.trustdeal.ai.AiLinkResolver aiLinkResolver) {
        this.properties = properties;
        this.mapper = mapper;
        this.aiLinkResolver = aiLinkResolver;
    }

    @Override
    public String sourceId() {
        return "google-hot-deals";
    }

    @Override
    public List<RawOffer> fetch() {
        String apiKey = resolveApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("trustdeal.sources.google.api-key manquant (SERPER_API_KEY / SERPAPI_API_KEY)");
        }
        properties.setApiKey(apiKey);

        String engine = properties.getEngine() == null ? "google_shopping" : properties.getEngine().trim().toLowerCase(Locale.ROOT);
        if ("google_shopping".equals(engine)) {
            return fetchShoppingDeals();
        }
        return fetchWebDeals();
    }

    private List<RawOffer> fetchShoppingDeals() {
        List<RawOffer> offers = new ArrayList<>();
        Map<String, String> immersiveByExternalId = new HashMap<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String query : properties.getQueries()) {
            if (query == null || query.isBlank()) continue;
            try {
                List<ShoppingCandidate> found = searchSerpApiShopping(query.trim());
                for (ShoppingCandidate c : found) {
                    RawOffer o = c.offer();
                    if (!isRealPromo(o)) continue;
                    String key = dedupeKey(o);
                    if (seen.add(key)) {
                        offers.add(o);
                        if (c.immersiveApi() != null && !c.immersiveApi().isBlank()) {
                            immersiveByExternalId.put(o.externalId(), c.immersiveApi());
                        }
                    }
                }
                log.info("Google Shopping '{}': {} offre(s) promo", query, found.size());
            } catch (Exception e) {
                log.warn("Recherche Google Shopping échouée pour '{}': {}", query, e.toString());
            }
            if (offers.size() >= properties.getMaxPages()) break;
        }
        resolveMerchantUrls(offers, immersiveByExternalId);
        // fallback: si URL Google non résolue, pointer vers une page marchand consultable
        for (int i = 0; i < offers.size(); i++) {
            RawOffer o = offers.get(i);
            if (o == null || !isGoogleUrl(o.url())) continue;
            String name = o.merchant() == null ? null : o.merchant().name();
            String domain = mapKnownDomain(name);
            if (domain == null && o.merchant() != null) domain = mapKnownDomain(o.merchant().domain());
            String q = URLEncoder.encode(shortSearchQuery(o.title(), o.brand()), StandardCharsets.UTF_8);
            String fallback;
            if (domain != null) {
                fallback = merchantSearchUrl(domain, q);
            } else {
                // marchand inconnu: lien de recherche Google (consultable) plutôt qu'un faux domaine
                fallback = "https://www.google.com/search?tbm=shop&q=" + q;
                domain = (o.merchant() == null || o.merchant().domain() == null) ? "google-shopping.merchant" : o.merchant().domain();
            }
            if (fallback == null) continue;
            RawMerchant merchant = new RawMerchant(
                    name == null ? domain : name, domain, null, null, "FR", null,
                    null, null, null, null, null, null, null, null, null
            );
            offers.set(i, new RawOffer(o.externalId(), o.gtin(), o.title(), o.brand(), o.category(), o.description(),
                    merchant, o.price(), o.listPrice(), o.shipping(), o.currency(), fallback, o.inStock(), o.couponCode(), o.imageUrl(), o.hotLevel(), false, fallback));
        }
        log.info("Google Shopping: {} offre(s) total (promo uniquement)", offers.size());
        return offers;
    }

    private String shortSearchQuery(String title, String brand) {
        String t = title == null ? "" : title.replaceAll("\\([^)]*\\)", " ").replaceAll("[^\\p{L}\\p{N} ]+", " ").replaceAll("\\s+", " ").trim();
        if (brand != null && !brand.isBlank() && !t.toLowerCase(Locale.ROOT).contains(brand.toLowerCase(Locale.ROOT))) {
            t = brand + " " + t;
        }
        String[] parts = t.split("\\s+");
        if (parts.length > 6) t = String.join(" ", java.util.Arrays.copyOfRange(parts, 0, 6));
        return t.isBlank() ? "promotion" : t;
    }

    private String merchantSearchUrl(String domain, String encodedQuery) {
        return switch (domain) {
            case "amazon.fr" -> "https://www.amazon.fr/s?k=" + encodedQuery;
            case "boulanger.com" -> "https://www.boulanger.com/resultats?tr=" + encodedQuery;
            case "darty.com" -> "https://www.darty.com/nav/recherche?text=" + encodedQuery;
            case "fnac.com" -> "https://www.fnac.com/SearchResult/ResultList.aspx?Search=" + encodedQuery;
            case "cdiscount.com" -> "https://www.cdiscount.com/search/10/" + encodedQuery + ".html";
            case "carrefour.fr" -> "https://www.carrefour.fr/s?q=" + encodedQuery;
            case "e.leclerc" -> "https://www.e.leclerc/recherche?q=" + encodedQuery;
            case "auchan.fr" -> "https://www.auchan.fr/recherche?text=" + encodedQuery;
            case "leroymerlin.fr" -> "https://www.leroymerlin.fr/search?q=" + encodedQuery;
            case "decathlon.fr" -> "https://www.decathlon.fr/search?Ntt=" + encodedQuery;
            case "notino.fr" -> "https://www.notino.fr/search.asp?exps=" + encodedQuery;
            case "printemps.com" -> "https://www.google.com/search?q=site%3Aprintemps.com+" + encodedQuery;
            case "natureetdecouvertes.com" -> "https://www.natureetdecouvertes.com/recherche?query=" + encodedQuery;
            case "zalando.fr" -> "https://www.zalando.fr/catalogue/?q=" + encodedQuery;
            case "but.fr" -> "https://www.but.fr/recherche?q=" + encodedQuery;
            default -> "https://www.google.com/search?q=site%3A" + URLEncoder.encode(domain, StandardCharsets.UTF_8) + "+" + encodedQuery;
        };
    }

    private List<RawOffer> fetchWebDeals() {
        Set<String> urls = collectResultUrls();
        log.info("Google deals: {} URL(s) candidates après recherche", urls.size());

        List<RawOffer> offers = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        int scanned = 0;
        for (String url : urls) {
            if (scanned >= properties.getMaxPages()) break;
            scanned++;
            try {
                RawOffer offer = fetchAndExtract(url);
                if (offer != null && isRealPromo(offer) && seen.add(dedupeKey(offer))) {
                    offers.add(offer);
                }
            } catch (Exception e) {
                log.debug("Google deal ignoré {}: {}", url, e.toString());
            }
        }
        log.info("Google deals: {} offre(s) extraites sur {} page(s)", offers.size(), scanned);
        return offers;
    }

    private Set<String> collectResultUrls() {
        Set<String> urls = new LinkedHashSet<>();
        for (String query : properties.getQueries()) {
            if (query == null || query.isBlank()) continue;
            try {
                urls.addAll(search(query.trim()));
            } catch (Exception e) {
                log.warn("Recherche Google échouée pour '{}': {}", query, e.toString());
            }
            if (urls.size() >= properties.getMaxPages() * 2) break;
        }
        return urls;
    }

    private List<String> search(String query) throws Exception {
        String provider = properties.getProvider() == null ? "serper" : properties.getProvider().trim().toLowerCase(Locale.ROOT);
        return switch (provider) {
            case "serpapi" -> searchSerpApi(query);
            default -> searchSerper(query);
        };
    }

    private List<String> searchSerper(String query) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("q", query);
        body.put("gl", properties.getCountry());
        body.put("hl", properties.getLocale());
        body.put("num", properties.getMaxResultsPerQuery());
        if (properties.getTbs() != null && !properties.getTbs().isBlank()) {
            body.put("tbs", properties.getTbs());
        }

        String response = restClient.post()
                .uri("https://google.serper.dev/search")
                .header("X-API-KEY", properties.getApiKey())
                .contentType(MediaType.APPLICATION_JSON)
                .body(mapper.writeValueAsString(body))
                .retrieve()
                .body(String.class);
        return extractLinks(mapper.readTree(response), "organic");
    }

    private List<String> searchSerpApi(String query) throws Exception {
        String location = "fr".equalsIgnoreCase(properties.getCountry()) ? "France" : properties.getCountry();
        StringBuilder url = new StringBuilder("https://serpapi.com/search.json?engine=google&q=")
                .append(URLEncoder.encode(query, StandardCharsets.UTF_8))
                .append("&location=").append(enc(location))
                .append("&google_domain=google.").append(enc(properties.getCountry().toLowerCase(Locale.ROOT)))
                .append("&gl=").append(enc(properties.getCountry()))
                .append("&hl=").append(enc(properties.getLocale()))
                .append("&num=").append(properties.getMaxResultsPerQuery());
        if (properties.getTbs() != null && !properties.getTbs().isBlank()) {
            url.append("&tbs=").append(enc(properties.getTbs()));
        }
        url.append("&api_key=").append(enc(properties.getApiKey()));
        // URI.create évite que RestClient/Spring ré-encode les % déjà encodés.
        String response = restClient.get().uri(URI.create(url.toString())).retrieve().body(String.class);
        JsonNode root = mapper.readTree(response);
        // SerpApi renvoie organic_results ; certains plans/outils peuvent renvoyer organic.
        List<String> links = extractLinks(root, "organic_results");
        if (links.isEmpty()) links = extractLinks(root, "organic");
        return links;
    }

    private List<ShoppingCandidate> searchSerpApiShopping(String query) throws Exception {
        String location = "fr".equalsIgnoreCase(properties.getCountry()) ? "France" : properties.getCountry();
        StringBuilder url = new StringBuilder("https://serpapi.com/search.json?engine=google_shopping&q=")
                .append(URLEncoder.encode(query, StandardCharsets.UTF_8))
                .append("&location=").append(enc(location))
                .append("&google_domain=google.").append(enc(properties.getCountry().toLowerCase(Locale.ROOT)))
                .append("&gl=").append(enc(properties.getCountry()))
                .append("&hl=").append(enc(properties.getLocale()))
                .append("&num=").append(properties.getMaxResultsPerQuery())
                .append("&api_key=").append(enc(properties.getApiKey()));
        String response = restClient.get().uri(URI.create(url.toString())).retrieve().body(String.class);
        JsonNode root = mapper.readTree(response);

        List<ShoppingCandidate> offers = new ArrayList<>();
        JsonNode arr = root.path("shopping_results");
        if (!arr.isArray()) return offers;
        for (JsonNode item : arr) {
            ShoppingCandidate offer = shoppingItemToOffer(item, query);
            if (offer != null) offers.add(offer);
        }
        return offers;
    }

    private ShoppingCandidate shoppingItemToOffer(JsonNode item, String query) {
        String title = text(item, "title");
        if (title == null || title.isBlank()) return null;

        // link = lien marchand ; product_link = page Google Shopping
        String link = firstNonBlank(text(item, "link"), text(item, "product_link"));
        if (link == null || link.isBlank()) return null;

        BigDecimal price = firstNonNull(
                toBigDecimal(item.get("extracted_price")),
                parseMoney(text(item, "price")));
        BigDecimal oldPrice = firstNonNull(
                toBigDecimal(item.get("extracted_old_price")),
                parseMoney(text(item, "old_price")));
        if (oldPrice != null && price != null && oldPrice.compareTo(price) <= 0) {
            oldPrice = null;
        }
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) return null;

        String source = firstNonBlank(text(item, "source"), domainOf(hostOf(link)));
        String domain = domainOf(hostOf(link));
        if (domain == null || domain.isBlank() || "unknown".equals(domain)
                || domain.endsWith("google.fr") || domain.endsWith("google.com")) {
            // Lien Google Shopping : pas de domaine marchand fiable, on garde le nom source.
            domain = slugDomain(source);
        }
        if (source == null || source.isBlank()) source = domain;
        String image = text(item, "thumbnail");
        String rating = text(item, "rating");
        String reviews = text(item, "reviews");
        String delivery = text(item, "delivery");

        StringBuilder desc = new StringBuilder();
        desc.append("Offre Google Shopping");
        if (source != null) desc.append(" — ").append(source);
        if (delivery != null && !delivery.isBlank()) desc.append(" • ").append(delivery);
        if (rating != null && !rating.isBlank()) desc.append(" • Note ").append(rating).append("/5");
        if (reviews != null && !reviews.isBlank()) desc.append(" (").append(reviews).append(" avis)");
        desc.append(".");

        String category = classifyCategory(title + " " + query + " " + source);
        String hotLevel = classifyHotLevel(price, oldPrice, title);
        if (hotLevel == null && oldPrice != null) hotLevel = "HOT";

        String externalId = "gs-" + Integer.toHexString((link + "|" + title).hashCode());
        RawMerchant merchant = new RawMerchant(
                source, domain, null, null, "FR", null,
                null, null, null, null, null, null, null, null, null
        );

        boolean directMerchantLink = !isGoogleUrl(link);
        RawOffer offer = new RawOffer(
                externalId,
                "google-shopping-" + Integer.toHexString(title.toLowerCase(Locale.ROOT).hashCode()),
                truncate(clean(title), 255),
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
                directMerchantLink,
                directMerchantLink ? null : link
        );
        String immersiveApi = firstNonBlank(text(item, "serpapi_immersive_product_api"), text(item, "immersive_product_page_token"));
        // si token seul, construire l'URL API
        if (immersiveApi != null && !immersiveApi.startsWith("http")) {
            immersiveApi = "https://serpapi.com/search.json?engine=google_immersive_product&page_token="
                    + URLEncoder.encode(immersiveApi, StandardCharsets.UTF_8);
        }
        return new ShoppingCandidate(offer, immersiveApi);
    }

    private String hostOf(String url) {
        try { return URI.create(url).getHost(); } catch (Exception e) { return null; }
    }

    private BigDecimal toBigDecimal(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) return null;
        if (node.isNumber()) return node.decimalValue();
        return parseMoney(node.asText());
    }

    /**
     * Résout quelques URLs Google Shopping vers une vraie page marchand.
     * Limité à maxUrlResolutions appels SerpApi (free tier friendly).
     */
    private void resolveMerchantUrls(List<RawOffer> offers, Map<String, String> immersiveByExternalId) {
        int budget = Math.max(0, properties.getMaxUrlResolutions());
        if (budget == 0) return;
        String provider = properties.getProvider() == null ? "serpapi" : properties.getProvider().trim().toLowerCase(Locale.ROOT);
        if (!"serpapi".equals(provider)) return; // résolution via SerpApi uniquement

        int used = 0;
        for (int i = 0; i < offers.size() && used < budget; i++) {
            RawOffer o = offers.get(i);
            if (o == null || !isGoogleUrl(o.url())) continue;
            try {
                String merchantUrl = null;
                String immersive = immersiveByExternalId == null ? null : immersiveByExternalId.get(o.externalId());
                if (immersive != null && !immersive.isBlank()) {
                    merchantUrl = resolveFromImmersiveProduct(immersive, o);
                }
                if (merchantUrl == null) {
                    merchantUrl = resolveOneMerchantUrl(o);
                }
                if (merchantUrl != null && !isGoogleUrl(merchantUrl) && isLikelyReachable(merchantUrl)) {
                    String domain = domainOf(hostOf(merchantUrl));
                    if (domain == null || domain.isBlank() || "unknown".equals(domain)) {
                        domain = slugDomain(o.merchant() == null ? null : o.merchant().name());
                    }
                    // si on a mappé un domaine connu par nom, on le préfère pour la confiance
                    String mapped = mapKnownDomain(o.merchant() == null ? null : o.merchant().name());
                    if (mapped != null) domain = mapped;
                    RawMerchant merchant = new RawMerchant(
                            o.merchant() == null ? domain : o.merchant().name(),
                            domain, null, null, "FR", null,
                            null, null, null, null, null, null, null, null, null
                    );
                    offers.set(i, new RawOffer(
                            o.externalId(), o.gtin(), o.title(), o.brand(), o.category(), o.description(),
                            merchant, o.price(), o.listPrice(), o.shipping(), o.currency(),
                            merchantUrl, o.inStock(), o.couponCode(), o.imageUrl(), o.hotLevel(),
                            true, o.fallbackUrl() != null ? o.fallbackUrl() : o.url()
                    ));
                    log.info("URL marchande résolue pour '{}': {}", o.title(), domain);
                }
            } catch (Exception e) {
                log.debug("Résolution URL échouée pour '{}': {}", o.title(), e.toString());
            } finally {
                used++;
            }
        }
        log.info("Résolution URL marchande: {}/{} appel(s) utilisés", used, budget);
    }

    private boolean isGoogleUrl(String url) {
        if (url == null) return true;
        try {
            String host = URI.create(url).getHost();
            return host != null && (host.contains("google.") || host.contains("googleusercontent."));
        } catch (Exception e) {
            return false;
        }
    }

    private String resolveFromImmersiveProduct(String immersiveApi, RawOffer offer) {
        try {
            String url = immersiveApi;
            if (!url.contains("api_key=")) {
                url = url + (url.contains("?") ? "&" : "?") + "api_key=" + enc(properties.getApiKey());
            }
            String response = restClient.get().uri(URI.create(url)).retrieve().body(String.class);
            JsonNode root = mapper.readTree(response);
            String expectedDomain = offer.merchant() == null ? null : mapKnownDomain(offer.merchant().name());

            // Cherche les offres marchandes dans plusieurs formes de réponse.
            List<String> candidates = new ArrayList<>();
            collectOfferLinks(root.path("product_results").path("offers"), candidates);
            collectOfferLinks(root.path("offers"), candidates);
            collectOfferLinks(root.path("product_results").path("pricing"), candidates);
            collectOfferLinks(root.path("product_results").path("sellers_results").path("online_sellers"), candidates);
            collectOfferLinks(root.path("sellers_results").path("online_sellers"), candidates);

            if (candidates.isEmpty()) return null;
            if (expectedDomain != null) {
                for (String c : candidates) {
                    String h = domainOf(hostOf(c));
                    if (h != null && (h.equals(expectedDomain) || h.endsWith("." + expectedDomain))) return c;
                }
            }
            // IA choisit parmi candidats réels si dispo
            if (aiLinkResolver != null && candidates.size() > 1) {
                String picked = aiLinkResolver.pickBestUrl(offer.title(),
                        offer.merchant() == null ? null : offer.merchant().name(), expectedDomain, candidates);
                if (picked != null) return picked;
            }
            return candidates.get(0);
        } catch (Exception e) {
            log.debug("Immersive product resolution échouée: {}", e.toString());
            return null;
        }
    }

    private void collectOfferLinks(JsonNode arr, List<String> out) {
        if (arr == null || arr.isMissingNode() || arr.isNull() || !arr.isArray()) return;
        for (JsonNode item : arr) {
            String link = firstNonBlank(text(item, "link"), text(item, "product_link"));
            if (link == null || isGoogleUrl(link)) continue;
            String host = domainOf(hostOf(link));
            if (host == null || host.isBlank() || "unknown".equals(host)) continue;
            if (host.endsWith("dealabs.com") || host.endsWith("ma-reduc.com") || host.endsWith("radins.com")
                    || host.endsWith("igraal.com") || host.endsWith("idealo.fr")) continue;
            if (!out.contains(link)) out.add(link);
            if (out.size() >= 10) return;
        }
    }

    private boolean isLikelyReachable(String url) {
        try {
            java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .followRedirects(java.net.http.HttpClient.Redirect.NORMAL)
                    .build();
            java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    .method("HEAD", java.net.http.HttpRequest.BodyPublishers.noBody())
                    .header("User-Agent", "Mozilla/5.0")
                    .build();
            java.net.http.HttpResponse<Void> resp = client.send(req, java.net.http.HttpResponse.BodyHandlers.discarding());
            int code = resp.statusCode();
            if (code >= 200 && code < 400) return true;
            // some sites block HEAD
            if (code == 405 || code == 403) return true;
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    private String resolveOneMerchantUrl(RawOffer offer) throws Exception {
        String source = offer.merchant() == null ? "" : offer.merchant().name();
        String expectedDomain = mapKnownDomain(source);
        String q = (offer.title() == null ? "" : offer.title()) + " " + source + " acheter";
        List<String> links = searchSerpApiWebLinks(q.trim(), 8);
        List<String> candidates = new ArrayList<>();
        for (String link : links) {
            if (link == null || isGoogleUrl(link)) continue;
            String host = domainOf(hostOf(link));
            if (host == null || host.isBlank() || "unknown".equals(host)) continue;
            if (BLOCKED_DOMAINS.contains(host)) continue;
            if (host.endsWith("dealabs.com") || host.endsWith("ma-reduc.com") || host.endsWith("radins.com")
                    || host.endsWith("igraal.com") || host.endsWith("idealo.fr") || host.endsWith("lecomparateur.fr")) continue;
            candidates.add(link);
        }
        if (candidates.isEmpty()) return null;

        // 1) déterministe: domaine attendu
        if (expectedDomain != null) {
            for (String c : candidates) {
                String h = domainOf(hostOf(c));
                if (h != null && (h.equals(expectedDomain) || h.endsWith("." + expectedDomain))) return c;
            }
        }

        // 2) IA (configurable): choisit parmi candidats réels uniquement
        if (aiLinkResolver != null) {
            String picked = aiLinkResolver.pickBestUrl(
                    offer.title(), source, expectedDomain, candidates);
            if (picked != null) return picked;
        }

        // 3) fallback déterministe: premier candidat non agrégateur
        return candidates.get(0);
    }

    private List<String> searchSerpApiWebLinks(String query, int num) throws Exception {
        String location = "fr".equalsIgnoreCase(properties.getCountry()) ? "France" : properties.getCountry();
        StringBuilder url = new StringBuilder("https://serpapi.com/search.json?engine=google&q=")
                .append(URLEncoder.encode(query, StandardCharsets.UTF_8))
                .append("&location=").append(enc(location))
                .append("&google_domain=google.").append(enc(properties.getCountry().toLowerCase(Locale.ROOT)))
                .append("&gl=").append(enc(properties.getCountry()))
                .append("&hl=").append(enc(properties.getLocale()))
                .append("&num=").append(Math.max(1, Math.min(num, 10)))
                .append("&api_key=").append(enc(properties.getApiKey()));
        String response = restClient.get().uri(URI.create(url.toString())).retrieve().body(String.class);
        JsonNode root = mapper.readTree(response);
        List<String> links = extractLinks(root, "organic_results");
        if (links.isEmpty()) links = extractLinks(root, "organic");
        return links;
    }

    private String slugDomain(String source) {
        String mapped = mapKnownDomain(source);
        if (mapped != null) return mapped;
        if (source == null || source.isBlank()) return "google-shopping";
        String s = source.toLowerCase(Locale.ROOT).trim()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
        if (s.isBlank()) s = "google-shopping";
        return s + ".merchant";
    }

    private String mapKnownDomain(String source) {
        if (source == null) return null;
        String s = source.toLowerCase(Locale.ROOT).trim();
        if (s.isEmpty()) return null;
        if (s.contains("amazon")) return "amazon.fr";
        if (s.contains("carrefour")) return "carrefour.fr";
        if (s.contains("leclerc") || s.contains("e.leclerc")) return "e.leclerc";
        if (s.contains("intermarch")) return "intermarche.com";
        if (s.contains("auchan")) return "auchan.fr";
        if (s.contains("lidl")) return "lidl.fr";
        if (s.contains("boulanger")) return "boulanger.com";
        if (s.contains("darty")) return "darty.com";
        if (s.contains("fnac")) return "fnac.com";
        if (s.contains("cdiscount")) return "cdiscount.com";
        if (s.contains("decathlon")) return "decathlon.fr";
        if (s.contains("leroy merlin")) return "leroymerlin.fr";
        if (s.contains("back market") || s.contains("backmarket")) return "backmarket.fr";
        if (s.contains("ldlc")) return "ldlc.com";
        if (s.contains("la redoute")) return "laredoute.fr";
        if (s.contains("monoprix")) return "monoprix.fr";
        if (s.contains("castorama")) return "castorama.fr";
        if (s.contains("conforama")) return "conforama.fr";
        if (s.contains("micromania")) return "micromania.fr";
        if (s.contains("sephora")) return "sephora.fr";
        if (s.contains("rue du commerce")) return "rueducommerce.fr";
        if (s.contains("materiel.net")) return "materiel.net";
        if (s.contains("galeries lafayette")) return "galerieslafayette.com";
        if (s.contains("showroompr")) return "showroomprive.com";
        if (s.contains("veepee")) return "veepee.fr";
        if (s.contains("manomano")) return "manomano.fr";
        if (s.contains("conrad")) return "conrad.fr";
        if (s.contains("alternate")) return "alternate.fr";
        if (s.contains("lagoona")) return "lagoona.fr";
        if (s.contains("cultura")) return "cultura.com";
        if (s.contains("but.fr") || s.equals("but")) return "but.fr";
        if (s.contains("ikea")) return "ikea.com";
        if (s.contains("notino")) return "notino.fr";
        if (s.contains("printemps")) return "printemps.com";
        if (s.contains("nature")) return "natureetdecouvertes.com";
        if (s.contains("zalando")) return "zalando.fr";
        return null;
    }

    private boolean isRealPromo(RawOffer o) {
        if (o == null) return false;
        if (o.hotLevel() != null) return true;
        if (o.listPrice() != null && o.price() != null && o.listPrice().compareTo(o.price()) > 0) {
            BigDecimal pct = o.listPrice().subtract(o.price())
                    .multiply(new BigDecimal("100"))
                    .divide(o.listPrice(), 2, java.math.RoundingMode.HALF_UP);
            return pct.compareTo(new BigDecimal("10")) >= 0;
        }
        return false;
    }

    private String dedupeKey(RawOffer o) {
        String title = o.title() == null ? "" : o.title().toLowerCase(Locale.ROOT);
        title = title.replaceAll("\\+.*$", " ");
        title = title.replaceAll("\\b(avec|bundle|pack|kit|lot de|version|nouvelle génération|nouvelle generation)\\b.*$", " ");
        title = title.replaceAll("\\b(noir|blanc|bleu|rouge|vert|gris|graphite|glacier|anthracite|silver|gold|midnight|starlight)\\b", " ");
        title = title.replaceAll("\\([^)]*\\)", " ");
        title = title.replaceAll("[^a-z0-9àâçéèêëîïôûùüÿñæœ ]", " ").replaceAll("\\s+", " ").trim();
        if (title.length() > 45) title = title.substring(0, 45);
        String merchant = o.merchant() == null ? "" : String.valueOf(o.merchant().domain());
        return merchant + "|" + title;
    }

    private List<String> extractLinks(JsonNode root, String field) {
        List<String> links = new ArrayList<>();
        JsonNode arr = root.path(field);
        if (!arr.isArray()) return links;
        for (JsonNode item : arr) {
            String link = text(item, "link");
            if (link == null) continue;
            try {
                URI uri = URI.create(link);
                String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
                if (host.isBlank() || BLOCKED_DOMAINS.contains(host)) continue;
                if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) continue;
                links.add(link);
            } catch (Exception ignored) {
                // URL invalide
            }
        }
        return links;
    }

    private RawOffer fetchAndExtract(String url) throws Exception {
        String html = restClient.get()
                .uri(URI.create(url))
                .header(HttpHeaders.ACCEPT_LANGUAGE, "fr-FR,fr;q=0.9,en;q=0.5")
                .retrieve()
                .body(String.class);
        if (html == null || html.isBlank()) return null;
        if (html.length() > 800_000) html = html.substring(0, 800_000);

        URI uri = URI.create(url);
        String domain = domainOf(uri.getHost());
        String merchantName = domain;

        String title = firstNonBlank(meta(OG_TITLE, html), tag(TITLE_TAG, html));
        String image = meta(OG_IMAGE, html);
        BigDecimal price = parseMoney(meta(META_PRICE, html));
        BigDecimal listPrice = null;
        String currency = firstNonBlank(meta(META_CURRENCY, html), "EUR");
        String brand = null;
        String coupon = extractCoupon(html);
        String metaDescription = meta(Pattern.compile("name=[\"']description[\"']\\s+content=[\"']([^\"']+)[\"']|content=[\"']([^\"']+)[\"']\\s+name=[\"']description[\"']", Pattern.CASE_INSENSITIVE), html);

        JsonNode product = findProductJsonLd(html);
        if (product != null) {
            title = firstNonBlank(text(product, "name"), title);
            image = firstNonBlank(image, extractImage(product));
            brand = extractBrand(product);
            JsonNode offersNode = product.path("offers");
            JsonNode offerNode = offersNode.isArray() ? offersNode.get(0) : offersNode;
            if (offerNode != null && !offerNode.isMissingNode()) {
                price = firstNonNull(parseMoney(text(offerNode, "price")), price);
                currency = firstNonBlank(text(offerNode, "priceCurrency"), currency);
                String availability = text(offerNode, "availability");
                // priceSpecification / highPrice as list price hint
                listPrice = parseMoney(text(offerNode, "highPrice"));
                if (listPrice != null && price != null && listPrice.compareTo(price) <= 0) listPrice = null;
            }
        }

        title = clean(title);
        if (title == null || title.length() < 5) return null;

        // Déduit un prix barré depuis le texte si JSON-LD ne l'a pas donné.
        if (listPrice == null) {
            listPrice = extractListPriceFromText(safeSnippet(html), price);
        }
        // Fallback prix depuis le texte visible (utile si pas de JSON-LD/meta)
        if (price == null) {
            price = extractPriceFromText(safeSnippet(html));
        }
        if (listPrice != null && price != null && listPrice.compareTo(price) <= 0) {
            listPrice = null;
        }

        // Heuristique HOT : il faut au moins un signal promo/prix.
        boolean hasPromoSignal = coupon != null || listPrice != null || PERCENT.matcher(title + " " + safeSnippet(html)).find();
        if (price == null && !hasPromoSignal) return null;

        String externalId = Integer.toHexString(url.hashCode());
        String category = classifyCategory((title == null ? "" : title) + " " + (brand == null ? "" : brand) + " " + domain);
        String hotLevel = classifyHotLevel(price, listPrice, title);
        String description = firstNonBlank(clean(metaDescription),
                "Deal détecté via recherche Google (" + domain + ")" + (hotLevel == null ? "." : " [" + hotLevel + "]."));

        RawMerchant merchant = new RawMerchant(
                merchantName, domain, null, null, "FR", null,
                null, null, null, null, null, null, null, null, null
        );

        return new RawOffer(
                externalId,
                "google-" + externalId,
                truncate(title, 255),
                truncate(brand, 255),
                category,
                description,
                merchant,
                price,
                listPrice,
                BigDecimal.ZERO,
                currency,
                url,
                null,
                coupon,
                image,
                hotLevel
        );
    }

    private JsonNode findProductJsonLd(String html) {
        Matcher m = JSON_LD.matcher(html);
        while (m.find()) {
            String json = m.group(1).trim();
            try {
                JsonNode node = mapper.readTree(json);
                JsonNode found = findProductNode(node);
                if (found != null) return found;
            } catch (Exception ignored) {
                // JSON-LD invalide
            }
        }
        return null;
    }

    private JsonNode findProductNode(JsonNode node) {
        if (node == null || node.isMissingNode()) return null;
        if (node.isArray()) {
            for (JsonNode item : node) {
                JsonNode found = findProductNode(item);
                if (found != null) return found;
            }
            return null;
        }
        if (node.isObject()) {
            String type = text(node, "@type");
            if (type != null && type.toLowerCase(Locale.ROOT).contains("product")) return node;
            if (node.has("@graph")) return findProductNode(node.get("@graph"));
        }
        return null;
    }

    private String extractImage(JsonNode product) {
        JsonNode img = product.get("image");
        if (img == null || img.isMissingNode()) return null;
        if (img.isTextual()) return img.asText();
        if (img.isArray() && img.size() > 0) {
            JsonNode first = img.get(0);
            if (first.isTextual()) return first.asText();
            if (first.isObject()) return text(first, "url");
        }
        if (img.isObject()) return text(img, "url");
        return null;
    }

    private String extractBrand(JsonNode product) {
        JsonNode brand = product.get("brand");
        if (brand == null || brand.isMissingNode()) return null;
        if (brand.isTextual()) return brand.asText();
        if (brand.isObject()) return text(brand, "name");
        return null;
    }

    private String extractCoupon(String html) {
        // Cherche dans une fenêtre de texte raisonnable.
        String text = safeSnippet(html);
        Matcher m = COUPON.matcher(text);
        while (m.find()) {
            String code = m.group(1);
            if (code == null) continue;
            code = code.trim().toUpperCase(Locale.ROOT);
            if (code.length() < 4 || code.length() > 24) continue;
            if (code.matches("\\d+")) continue;
            if (Set.of("PROMO", "CODE", "COUPON", "REDUCTION").contains(code)) continue;
            return code;
        }
        return null;
    }

    private String safeSnippet(String html) {
        String s = html.replaceAll("(?is)<script.*?>.*?</script>", " ")
                .replaceAll("(?is)<style.*?>.*?</style>", " ")
                .replaceAll("(?is)<[^>]+>", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return s.length() > 6000 ? s.substring(0, 6000) : s;
    }

    private String meta(Pattern pattern, String html) {
        Matcher m = pattern.matcher(html);
        if (!m.find()) return null;
        for (int i = 1; i <= m.groupCount(); i++) {
            if (m.group(i) != null && !m.group(i).isBlank()) return clean(m.group(i));
        }
        return null;
    }

    private String tag(Pattern pattern, String html) {
        Matcher m = pattern.matcher(html);
        return m.find() ? clean(m.group(1)) : null;
    }

    private BigDecimal parseMoney(String value) {
        if (value == null) return null;
        String v = value.trim().replace('\u00A0', ' ').replace(" ", "");
        if (v.isBlank()) return null;
        Matcher m = Pattern.compile("(\\d{1,3}(?:[.,\\s]\\d{3})*(?:[.,]\\d{2})|\\d+(?:[.,]\\d{2})?)").matcher(v);
        if (!m.find()) return null;
        String n = m.group(1);
        // normalise 1.234,56 / 1,234.56 / 12,90
        if (n.contains(",") && n.contains(".")) {
            if (n.lastIndexOf(',') > n.lastIndexOf('.')) {
                n = n.replace(".", "").replace(',', '.');
            } else {
                n = n.replace(",", "");
            }
        } else if (n.contains(",")) {
            n = n.replace(',', '.');
        }
        try {
            return new BigDecimal(n);
        } catch (Exception e) {
            return null;
        }
    }

    private String text(JsonNode node, String field) {
        if (node == null) return null;
        JsonNode v = node.get(field);
        if (v == null || v.isNull() || v.isMissingNode()) return null;
        String s = v.asText();
        return (s == null || s.isBlank() || "null".equals(s)) ? null : s.trim();
    }

    private String domainOf(String host) {
        if (host == null) return "unknown";
        String h = host.toLowerCase(Locale.ROOT).trim();
        if (h.startsWith("www.")) h = h.substring(4);
        return h;
    }

    private String clean(String s) {
        if (s == null) return null;
        String v = s.replaceAll("\\s+", " ").trim();
        return v.isBlank() ? null : v;
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }

    private String firstNonBlank(String... values) {
        if (values == null) return null;
        for (String v : values) if (v != null && !v.isBlank()) return v;
        return null;
    }

    private BigDecimal firstNonNull(BigDecimal... values) {
        if (values == null) return null;
        for (BigDecimal v : values) if (v != null) return v;
        return null;
    }

    private String enc(String v) { return URLEncoder.encode(v == null ? "" : v, StandardCharsets.UTF_8); }

    private String resolveApiKey() {
        String key = properties.getApiKey();
        if (key != null && !key.isBlank()) return key.trim();
        key = getenv("SERPER_API_KEY");
        if (key != null && !key.isBlank()) return key.trim();
        key = getenv("SERPAPI_API_KEY");
        if (key != null && !key.isBlank()) return key.trim();
        key = getenv("GOOGLE_DEALS_API_KEY");
        if (key != null && !key.isBlank()) return key.trim();
        return null;
    }

    private String getenv(String name) {
        try {
            return System.getenv(name);
        } catch (Exception ignored) {
            return null;
        }
    }

    private String classifyCategory(String text) {
        String t = text == null ? "" : text.toLowerCase(Locale.ROOT);
        if (containsAny(t, "smartphone", "iphone", "samsung", "ecouteur", "écouteur", "casque", "pc", "ordinateur", "tv", "ecran", "écran", "tablette", "montre connect", "console", "gpu", "ssd")) return "High-Tech";
        if (containsAny(t, "aspirateur", "robot", "cafe", "café", "cafetiere", "cafetière", "airfryer", "cuisine", "meuble", "matelas", "lampe", "electromenager", "électroménager", "lave-vaisselle", "frigo")) return "Maison";
        if (containsAny(t, "basket", "sneaker", "nike", "adidas", "manteau", "veste", "pantalon", "sac", "chaussure", "vetement", "vêtement", "robe", "jean")) return "Mode";
        if (containsAny(t, "esim", "e-sim", "valise", "bagage", "sac a dos voyage", "adaptateur", "hotel", "hôtel", "vol")) return "Voyage";
        return "Divers";
    }

    private String classifyHotLevel(BigDecimal price, BigDecimal listPrice, String title) {
        BigDecimal discountPct = discountPct(price, listPrice);
        if (discountPct == null) {
            discountPct = discountPctFromText(title);
        }
        if (discountPct == null) return null;
        if (discountPct.compareTo(new BigDecimal("40")) >= 0) return "SUPER_HOT";
        if (discountPct.compareTo(new BigDecimal("20")) >= 0) return "HOT";
        return null;
    }

    private BigDecimal discountPct(BigDecimal price, BigDecimal listPrice) {
        if (price == null || listPrice == null) return null;
        if (price.compareTo(BigDecimal.ZERO) <= 0 || listPrice.compareTo(price) <= 0) return null;
        return listPrice.subtract(price)
                .multiply(new BigDecimal("100"))
                .divide(listPrice, 2, java.math.RoundingMode.HALF_UP);
    }

    private BigDecimal discountPctFromText(String text) {
        if (text == null) return null;
        Matcher m = Pattern.compile("(-|−)\\s*(\\d{1,2})\\s*%").matcher(text);
        if (m.find()) {
            try {
                return new BigDecimal(m.group(2));
            } catch (Exception ignored) {}
        }
        return null;
    }

    private BigDecimal extractListPriceFromText(String text, BigDecimal currentPrice) {
        if (text == null || currentPrice == null || currentPrice.compareTo(BigDecimal.ZERO) <= 0) return null;
        Matcher m = Pattern.compile("(?:prix barr[eé]|prix conseill[eé]|avant|était|etait)\\D{0,30}(\\d{1,4}(?:[.,]\\d{2})?)\\s*€", Pattern.CASE_INSENSITIVE)
                .matcher(text);
        if (m.find()) {
            BigDecimal lp = parseMoney(m.group(1));
            if (lp != null && lp.compareTo(currentPrice) > 0) return lp;
        }
        return null;
    }

    private BigDecimal extractPriceFromText(String text) {
        if (text == null) return null;
        // Cherche un prix € proche de mots-clés d'achat
        Matcher m = Pattern.compile("(?:prix|acheter|offre|promo|vente|seulement|à partir de|a partir de)\\D{0,40}(\\d{1,4}(?:[.,]\\d{2})?)\\s*€", Pattern.CASE_INSENSITIVE)
                .matcher(text);
        if (m.find()) {
            BigDecimal p = parseMoney(m.group(1));
            if (p != null && p.compareTo(new BigDecimal("1")) >= 0 && p.compareTo(new BigDecimal("50000")) <= 0) return p;
        }
        return null;
    }

    private boolean containsAny(String haystack, String... needles) {
        for (String n : needles) {
            if (haystack.contains(n)) return true;
        }
        return false;
    }
}
