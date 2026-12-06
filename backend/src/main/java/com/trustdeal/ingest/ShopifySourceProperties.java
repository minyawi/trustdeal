package com.trustdeal.ingest;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Configuration du connecteur Shopify.
 *
 * N'activez que des boutiques dont vous avez vérifié les conditions d'utilisation.
 * Certaines boutiques désactivent /products.json ou bloquent les appels automatisés.
 */
@Component
@ConfigurationProperties(prefix = "trustdeal.sources.shopify")
public class ShopifySourceProperties {

    private boolean enabled = false;
    private String currency = "EUR";
    private int maxPages = 2;
    private int pageSize = 250;
    private List<Store> stores = new ArrayList<>();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public int getMaxPages() {
        return maxPages;
    }

    public void setMaxPages(int maxPages) {
        this.maxPages = maxPages;
    }

    public int getPageSize() {
        return pageSize;
    }

    public void setPageSize(int pageSize) {
        this.pageSize = pageSize;
    }

    public List<Store> getStores() {
        return stores;
    }

    public void setStores(List<Store> stores) {
        this.stores = stores == null ? new ArrayList<>() : stores;
    }

    /**
     * Métadonnées optionnelles : plus elles sont complètes, plus le score de confiance
     * du marchand est pertinent. Sans métadonnées, la confiance affichée reste faible.
     */
    public static class Store {

        private String domain;
        private String name;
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

        public String getDomain() {
            return domain;
        }

        public void setDomain(String domain) {
            this.domain = domain;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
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
