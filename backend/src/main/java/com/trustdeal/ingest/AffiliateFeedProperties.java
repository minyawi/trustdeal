package com.trustdeal.ingest;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Configuration du connecteur générique de flux affilié.
 *
 * Un même connecteur peut lire plusieurs flux CSV ou XML. Le mapping permet
 * d'adapter TrustDeal au format de chaque réseau (Awin, Effiliation, Kwanko,
 * CJ, Rakuten, flux marchand maison…).
 *
 * Exemple minimal :
 *
 * <pre>
 * trustdeal:
 *   sources:
 *     affiliate:
 *       enabled: true
 *       feeds:
 *         - id: awin-fr
 *           format: CSV
 *           location: https://productdata.awin.com/datafeed/download/...
 *           delimiter: ";"
 *           mapping:
 *             gtin: ean
 *             title: product_name
 *             price: search_price
 *             url: aw_deep_link
 *             merchantDomain: merchant_domain
 * </pre>
 */
@Component
@ConfigurationProperties(prefix = "trustdeal.sources.affiliate")
public class AffiliateFeedProperties {

    private boolean enabled = false;
    private List<Feed> feeds = new ArrayList<>();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public List<Feed> getFeeds() {
        return feeds;
    }

    public void setFeeds(List<Feed> feeds) {
        this.feeds = feeds == null ? new ArrayList<>() : feeds;
    }

    public enum Format {
        CSV,
        XML
    }

    public static class Feed {

        /** Identifiant lisible pour les logs (ex. awin-fr, effiliation-maison). */
        private String id;

        private Format format = Format.CSV;

        /** URL http(s), classpath: ou file:. */
        private String location;

        private String charset = "UTF-8";

        /** Séparateur CSV. Ignoré en XML. */
        private char delimiter = ';';

        /** Le CSV contient-il une ligne d'en-tête ? Ignoré en XML. */
        private boolean hasHeader = true;

        /** Nom de l'élément racine d'une ligne en XML (ex. product, item, offer). */
        private String recordTag = "product";

        /** Devise par défaut si le flux ne la fournit pas. */
        private String currency = "EUR";

        /**
         * Mapping champ TrustDeal → nom de colonne CSV ou balise XML.
         * Les clés absentes utilisent le même nom que le champ TrustDeal.
         */
        private Map<String, String> mapping = new LinkedHashMap<>();

        /** Métadonnées vendeur par défaut, utilisées si le flux ne les fournit pas. */
        private MerchantDefaults merchant = new MerchantDefaults();

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public Format getFormat() {
            return format;
        }

        public void setFormat(Format format) {
            this.format = format;
        }

        public String getLocation() {
            return location;
        }

        public void setLocation(String location) {
            this.location = location;
        }

        public String getCharset() {
            return charset;
        }

        public void setCharset(String charset) {
            this.charset = charset;
        }

        public char getDelimiter() {
            return delimiter;
        }

        public void setDelimiter(char delimiter) {
            this.delimiter = delimiter;
        }

        public boolean isHasHeader() {
            return hasHeader;
        }

        public void setHasHeader(boolean hasHeader) {
            this.hasHeader = hasHeader;
        }

        public String getRecordTag() {
            return recordTag;
        }

        public void setRecordTag(String recordTag) {
            this.recordTag = recordTag;
        }

        public String getCurrency() {
            return currency;
        }

        public void setCurrency(String currency) {
            this.currency = currency;
        }

        public Map<String, String> getMapping() {
            return mapping;
        }

        public void setMapping(Map<String, String> mapping) {
            this.mapping = mapping == null ? new LinkedHashMap<>() : mapping;
        }

        public MerchantDefaults getMerchant() {
            return merchant;
        }

        public void setMerchant(MerchantDefaults merchant) {
            this.merchant = merchant == null ? new MerchantDefaults() : merchant;
        }
    }

    /**
     * Valeurs vendeur par défaut. Elles sont fusionnées avec les colonnes du flux :
     * une valeur présente dans le flux est prioritaire.
     */
    public static class MerchantDefaults {

        private String name;
        private String domain;
        private String country = "FR";
        private String legalName;
        private String siren;
        private LocalDate domainCreatedAt;
        private Double rating;
        private Integer reviewCount;
        private Boolean acceptsCard;
        private Boolean acceptsPaypal;
        private Boolean wireOnly;
        private Integer returnDays;
        private Boolean hasCgv;
        private Boolean hasContactPage;
        private Integer incidents;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getDomain() {
            return domain;
        }

        public void setDomain(String domain) {
            this.domain = domain;
        }

        public String getCountry() {
            return country;
        }

        public void setCountry(String country) {
            this.country = country;
        }

        public String getLegalName() {
            return legalName;
        }

        public void setLegalName(String legalName) {
            this.legalName = legalName;
        }

        public String getSiren() {
            return siren;
        }

        public void setSiren(String siren) {
            this.siren = siren;
        }

        public LocalDate getDomainCreatedAt() {
            return domainCreatedAt;
        }

        public void setDomainCreatedAt(LocalDate domainCreatedAt) {
            this.domainCreatedAt = domainCreatedAt;
        }

        public Double getRating() {
            return rating;
        }

        public void setRating(Double rating) {
            this.rating = rating;
        }

        public Integer getReviewCount() {
            return reviewCount;
        }

        public void setReviewCount(Integer reviewCount) {
            this.reviewCount = reviewCount;
        }

        public Boolean getAcceptsCard() {
            return acceptsCard;
        }

        public void setAcceptsCard(Boolean acceptsCard) {
            this.acceptsCard = acceptsCard;
        }

        public Boolean getAcceptsPaypal() {
            return acceptsPaypal;
        }

        public void setAcceptsPaypal(Boolean acceptsPaypal) {
            this.acceptsPaypal = acceptsPaypal;
        }

        public Boolean getWireOnly() {
            return wireOnly;
        }

        public void setWireOnly(Boolean wireOnly) {
            this.wireOnly = wireOnly;
        }

        public Integer getReturnDays() {
            return returnDays;
        }

        public void setReturnDays(Integer returnDays) {
            this.returnDays = returnDays;
        }

        public Boolean getHasCgv() {
            return hasCgv;
        }

        public void setHasCgv(Boolean hasCgv) {
            this.hasCgv = hasCgv;
        }

        public Boolean getHasContactPage() {
            return hasContactPage;
        }

        public void setHasContactPage(Boolean hasContactPage) {
            this.hasContactPage = hasContactPage;
        }

        public Integer getIncidents() {
            return incidents;
        }

        public void setIncidents(Integer incidents) {
            this.incidents = incidents;
        }
    }
}
