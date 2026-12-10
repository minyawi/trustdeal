package com.trustdeal.ingest;

import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Parseur générique de flux affilié CSV ou XML.
 *
 * Il ne dépend d'aucun réseau : le mapping est fourni par la configuration.
 * Le parseur produit des {@link RawOffer} même pour une ligne invalide, afin que
 * le pipeline puisse compter les lignes ignorées au lieu de les perdre.
 */
@Component
public class AffiliateFeedParser {

    /** Champs normalisés que le mapping peut redéfinir. */
    static final List<String> FIELDS = List.of(
            "externalId", "gtin", "title", "brand", "category", "description",
            "price", "listPrice", "salePrice", "shipping", "currency", "url", "inStock", "couponCode",
            "merchantName", "merchantDomain", "merchantLegalName", "merchantSiren",
            "merchantCountry", "merchantDomainCreatedAt", "merchantRating",
            "merchantReviewCount", "merchantAcceptsCard", "merchantAcceptsPaypal",
            "merchantWireOnly", "merchantReturnDays", "merchantHasCgv",
            "merchantHasContactPage", "merchantIncidents",
            "imageUrl"
    );

    private static final Set<String> CATEGORIES = Set.of(
            "High-Tech", "Gaming", "Maison", "Livres", "Sport", "Divers"
    );

    private static final DateTimeFormatter FR_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public List<RawOffer> parse(String content, AffiliateFeedProperties.Feed feed) {
        if (content == null || content.isBlank()) {
            return List.of();
        }
        return feed.getFormat() == AffiliateFeedProperties.Format.XML
                ? parseXml(content, feed)
                : parseCsv(content, feed);
    }

    // ------------------------------------------------------------------
    // CSV
    // ------------------------------------------------------------------

    private List<RawOffer> parseCsv(String content, AffiliateFeedProperties.Feed feed) {
        List<List<String>> rows = splitCsv(stripBom(content), feed.getDelimiter());
        if (rows.isEmpty()) {
            return List.of();
        }

        List<String> headers = feed.isHasHeader()
                ? rows.get(0).stream().map(this::normalizeHeader).toList()
                : List.of();
        int start = feed.isHasHeader() ? 1 : 0;

        List<RawOffer> offers = new ArrayList<>();
        for (int i = start; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            if (row.isEmpty() || row.stream().allMatch(String::isBlank)) {
                continue;
            }
            Map<String, String> values = new LinkedHashMap<>();
            for (String field : FIELDS) {
                values.put(field, csvValue(field, row, headers, feed));
            }
            offers.add(toOffer(values, feed));
        }
        return offers;
    }

    private String csvValue(String field,
                            List<String> row,
                            List<String> headers,
                            AffiliateFeedProperties.Feed feed) {
        String source = feed.getMapping().getOrDefault(field, field);
        if (source == null || source.isBlank()) {
            return null;
        }

        if (!feed.isHasHeader()) {
            // Sans en-tête, le mapping peut contenir un index de colonne.
            try {
                int index = Integer.parseInt(source.trim());
                return index >= 0 && index < row.size() ? row.get(index) : null;
            } catch (NumberFormatException e) {
                return null;
            }
        }

        int index = headers.indexOf(normalizeHeader(source));
        return index >= 0 && index < row.size() ? row.get(index) : null;
    }

    /**
     * Découpe un CSV en respectant les guillemets, les guillemets échappés
     * et les retours à la ligne à l'intérieur d'un champ.
     */
    static List<List<String>> splitCsv(String content, char delimiter) {
        List<List<String>> rows = new ArrayList<>();
        List<String> current = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;

        for (int i = 0; i < content.length(); i++) {
            char c = content.charAt(i);

            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < content.length() && content.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    field.append(c);
                }
                continue;
            }

            if (c == '"') {
                inQuotes = true;
            } else if (c == delimiter) {
                current.add(field.toString());
                field.setLength(0);
            } else if (c == '\n') {
                current.add(field.toString());
                field.setLength(0);
                rows.add(current);
                current = new ArrayList<>();
            } else if (c != '\r') {
                field.append(c);
            }
        }

        if (field.length() > 0 || !current.isEmpty()) {
            current.add(field.toString());
            rows.add(current);
        }

        rows.removeIf(row -> row.size() == 1 && row.get(0).isBlank());
        return rows;
    }

    private String normalizeHeader(String value) {
        return value == null ? "" : stripBom(value).trim().toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------------
    // XML
    // ------------------------------------------------------------------

    private List<RawOffer> parseXml(String content, AffiliateFeedProperties.Feed feed) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);

            DocumentBuilder builder = factory.newDocumentBuilder();
            Document document = builder.parse(new org.xml.sax.InputSource(new StringReader(content)));

            NodeList records = document.getElementsByTagNameNS("*", feed.getRecordTag());
            if (records.getLength() == 0) {
                records = document.getElementsByTagName(feed.getRecordTag());
            }

            List<RawOffer> offers = new ArrayList<>();
            for (int i = 0; i < records.getLength(); i++) {
                Node node = records.item(i);
                if (!(node instanceof Element record)) {
                    continue;
                }
                Map<String, String> values = new LinkedHashMap<>();
                for (String field : FIELDS) {
                    String source = feed.getMapping().getOrDefault(field, field);
                    values.put(field, source == null || source.isBlank()
                            ? null
                            : xmlValue(record, source));
                }
                offers.add(toOffer(values, feed));
            }
            return offers;
        } catch (Exception e) {
            throw new IllegalStateException("Flux XML illisible"
                    + (feed.getId() == null ? "" : " (" + feed.getId() + ")"), e);
        }
    }

    /**
     * Lit une balise simple ({@code gtin}) ou un chemin imbriqué ({@code merchant/domain}).
     */
    private String xmlValue(Element record, String path) {
        String[] parts = path.trim().split("[/.]");
        Element current = record;

        for (int i = 0; i < parts.length; i++) {
            Element next = firstChild(current, parts[i].trim());
            if (next == null) {
                return null;
            }
            current = next;
        }
        return current.getTextContent();
    }

    private Element firstChild(Element parent, String name) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (node instanceof Element element && matchesName(element, name)) {
                return element;
            }
        }
        return null;
    }

    private boolean matchesName(Element element, String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        if (name.equals(element.getTagName())) {
            return true;
        }
        String local = element.getLocalName();
        if (local != null && name.equals(local)) {
            return true;
        }
        int colon = element.getTagName().indexOf(':');
        return colon >= 0 && name.equals(element.getTagName().substring(colon + 1));
    }

    // ------------------------------------------------------------------
    // Normalisation
    // ------------------------------------------------------------------

    private RawOffer toOffer(Map<String, String> values, AffiliateFeedProperties.Feed feed) {
        String title = trimToNull(values.get("title"));
        String declaredGtin = firstNonBlank(values.get("gtin"), values.get("mpn"),
                values.get("upc"), values.get("isbn"));
        // Certains flux utilisent des EAN factices (XXXXXXXXXXXXX, 0000000000000…).
        // Les garder comme identité fusionne des produits différents : on retombe
        // alors sur l'identifiant unique du flux (aw_product_id / id).
        String gtin = isUsableGtin(declaredGtin)
                ? declaredGtin
                : firstNonBlank(values.get("externalId"), declaredGtin);

        BigDecimal regularPrice = parseMoney(values.get("price"));
        BigDecimal salePrice = parseMoney(values.get("salePrice"));
        BigDecimal declaredListPrice = parseMoney(values.get("listPrice"));

        // Google Shopping : "price" = prix catalogue, "sale_price" = prix promo.
        // Awin classique : "price" = search_price (prix courant), "listPrice" = rrp_price.
        BigDecimal price = regularPrice;
        BigDecimal listPrice = declaredListPrice;
        if (salePrice != null && salePrice.compareTo(BigDecimal.ZERO) > 0
                && regularPrice != null && salePrice.compareTo(regularPrice) < 0) {
            price = salePrice;
            listPrice = regularPrice;
        } else if (price == null) {
            price = salePrice;
        }
        // Un prix barré n'a de sens que s'il est strictement supérieur au prix courant.
        if (listPrice != null && (price == null || listPrice.compareTo(price) <= 0)) {
            listPrice = null;
        }

        BigDecimal shipping = parseMoney(values.get("shipping"));
        String url = firstNonBlank(values.get("url"), values.get("link"), values.get("aw_deep_link"));
        String imageUrl = firstNonBlank(values.get("imageUrl"), values.get("merchant_image_url"), values.get("large_image"), values.get("image_link"), values.get("aw_image_url"), values.get("thumbnail"));
        Boolean inStock = parseBoolean(values.get("inStock"));
        if (inStock == null) inStock = parseAvailability(values.get("inStock"));

        return new RawOffer(
                trimToNull(values.get("externalId")),
                truncate(gtin, 255),
                truncate(title, 255),
                truncate(trimToNull(values.get("brand")), 255),
                mapCategory(values.get("category"), title),
                truncate(stripHtml(values.get("description")), 1000),
                toMerchant(values, feed.getMerchant()),
                price,
                listPrice,
                shipping,
                firstNonBlank(currencyFromPrice(values.get("salePrice")),
                        currencyFromPrice(values.get("price")),
                        values.get("currency"), feed.getCurrency()),
                url,
                inStock,
                trimToNull(values.get("couponCode")),
                imageUrl
        );
    }

    /** Extrait une devise ISO (ex. "2.95 EUR" → EUR) des flux Google Shopping. */
    private String currencyFromPrice(String value) {
        if (value == null) return null;
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\\b([A-Z]{3})\\b")
                .matcher(value.trim());
        return matcher.find() ? matcher.group(1) : null;
    }

    /**
     * Un identifiant produit exploitable ne doit pas être un faux EAN :
     * ni caractère répété (XXXX…, 0000…), ni valeur trop courte, ni texte sans chiffre.
     */
    private boolean isUsableGtin(String value) {
        if (value == null) {
            return false;
        }
        String v = value.trim();
        if (v.length() < 6) {
            return false;
        }
        String upper = v.toUpperCase(Locale.ROOT);
        if (upper.matches("^(.)\\1+$")) {
            return false;
        }
        if (upper.contains("XXX")) {
            return false;
        }
        if (v.matches("^\\d+$")) {
            return v.length() >= 8 && !v.matches("^0+$");
        }
        return v.chars().anyMatch(Character::isDigit);
    }

    private Boolean parseAvailability(String value) {
        if (value == null) return null;
        String v = value.trim().toLowerCase(java.util.Locale.ROOT);
        if (v.equals("in stock") || v.equals("in_stock") || v.equals("available")) return true;
        if (v.equals("out of stock") || v.equals("out_of_stock") || v.equals("preorder")) return false;
        return null;
    }

    private RawMerchant toMerchant(Map<String, String> values,
                                   AffiliateFeedProperties.MerchantDefaults defaults) {
        return new RawMerchant(
                firstNonBlank(values.get("merchantName"), defaults.getName()),
                firstNonBlank(values.get("merchantDomain"), defaults.getDomain()),
                firstNonBlank(values.get("merchantLegalName"), defaults.getLegalName()),
                firstNonBlank(values.get("merchantSiren"), defaults.getSiren()),
                firstNonBlank(values.get("merchantCountry"), defaults.getCountry()),
                firstNonNull(parseDate(values.get("merchantDomainCreatedAt")),
                        defaults.getDomainCreatedAt()),
                firstNonNull(parseDouble(values.get("merchantRating")), defaults.getRating()),
                firstNonNull(parseInteger(values.get("merchantReviewCount")),
                        defaults.getReviewCount()),
                firstNonNull(parseBoolean(values.get("merchantAcceptsCard")),
                        defaults.getAcceptsCard()),
                firstNonNull(parseBoolean(values.get("merchantAcceptsPaypal")),
                        defaults.getAcceptsPaypal()),
                firstNonNull(parseBoolean(values.get("merchantWireOnly")),
                        defaults.getWireOnly()),
                firstNonNull(parseInteger(values.get("merchantReturnDays")),
                        defaults.getReturnDays()),
                firstNonNull(parseBoolean(values.get("merchantHasCgv")), defaults.getHasCgv()),
                firstNonNull(parseBoolean(values.get("merchantHasContactPage")),
                        defaults.getHasContactPage()),
                firstNonNull(parseInteger(values.get("merchantIncidents")),
                        defaults.getIncidents())
        );
    }

    BigDecimal parseMoney(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        String cleaned = value.trim()
                .replace("\u00A0", "")
                .replace("'", "")
                .replaceAll("[^0-9,.'-]", "");

        if (cleaned.isBlank()) {
            return null;
        }

        boolean hasComma = cleaned.contains(",");
        boolean hasDot = cleaned.contains(".");

        if (hasComma && hasDot) {
            if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                cleaned = cleaned.replace(".", "").replace(',', '.');
            } else {
                cleaned = cleaned.replace(",", "");
            }
        } else if (hasComma) {
            cleaned = cleaned.replace(',', '.');
        } else if (hasDot && cleaned.matches("\\d{1,3}(\\.\\d{3})+")) {
            // 1.234 → 1234 (séparateur de milliers européen)
            cleaned = cleaned.replace(".", "");
        }

        try {
            return new BigDecimal(cleaned);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    Boolean parseBoolean(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT).replace('_', ' ');
        if (Set.of("true", "1", "yes", "oui", "y", "o", "in stock", "en stock",
                "disponible", "available").contains(normalized)) {
            return true;
        }
        if (Set.of("false", "0", "no", "non", "n", "out of stock", "rupture",
                "indisponible", "unavailable", "preorder", "backorder").contains(normalized)) {
            return false;
        }
        return null;
    }

    Integer parseInteger(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(value.trim().replaceAll("[^0-9-]", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    Double parseDouble(String value) {
        BigDecimal money = parseMoney(value);
        return money == null ? null : money.doubleValue();
    }

    LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        try {
            return LocalDate.parse(trimmed);
        } catch (Exception ignored) {
            try {
                return LocalDate.parse(trimmed, FR_DATE);
            } catch (Exception e) {
                return null;
            }
        }
    }

    private String mapCategory(String raw, String title) {
        if (raw != null) {
            String trimmed = raw.trim();
            for (String category : CATEGORIES) {
                if (category.equalsIgnoreCase(trimmed)) {
                    return category;
                }
            }
        }

        String haystack = ((raw == null ? "" : raw) + " " + (title == null ? "" : title))
                .toLowerCase(Locale.ROOT);

        if (containsAny(haystack, "console", "gaming", "jeu vidéo", "game", "manette")) {
            return "Gaming";
        }
        if (containsAny(haystack, "casque", "écouteur", "audio", "enceinte", "tv", "télé",
                "ordinateur", "laptop", "smartphone", "phone", "camera", "tech", "electronics")) {
            return "High-Tech";
        }
        if (containsAny(haystack, "livre", "book", "roman", "bd", "manga")) {
            return "Livres";
        }
        if (containsAny(haystack, "sport", "yoga", "fitness", "vélo", "running", "gym")) {
            return "Sport";
        }
        if (containsAny(haystack, "maison", "cuisine", "meuble", "café", "jardin", "home", "kitchen")) {
            return "Maison";
        }
        return "Divers";
    }

    private boolean containsAny(String haystack, String... needles) {
        for (String needle : needles) {
            if (haystack.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private String stripHtml(String html) {
        if (html == null) {
            return null;
        }
        String text = html.replaceAll("<[^>]+>", " ")
                .replaceAll("\\s+", " ")
                .replaceAll("\\s+([.,;:!?])", "$1")
                .trim();
        if (text.isEmpty()) {
            return null;
        }
        return text.length() <= 1000 ? text : text.substring(0, 1000);
    }

    private String stripBom(String value) {
        return value != null && value.startsWith("\uFEFF") ? value.substring(1) : value;
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    private <T> T firstNonNull(T first, T second) {
        return first != null ? first : second;
    }
}
