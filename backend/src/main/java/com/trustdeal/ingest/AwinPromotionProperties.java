package com.trustdeal.ingest;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "trustdeal.sources.awin")
public class AwinPromotionProperties {

    /** Active le connecteur promotions Awin. */
    private boolean enabled = false;

    /** Publisher ID Awin (compte éditeur). */
    private String publisherId = "";

    /** Token API Awin (Bearer). A fournir via variable d'environnement, pas en clair. */
    private String apiToken = "";

    /** Endpoint API. */
    private String apiBaseUrl = "https://api.awin.com";

    /** Filtre membership (joined par défaut). */
    private String membership = "joined";

    /** Filtre statut (active par défaut). */
    private String status = "active";

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getPublisherId() { return publisherId; }
    public void setPublisherId(String publisherId) { this.publisherId = publisherId; }
    public String getApiToken() { return apiToken; }
    public void setApiToken(String apiToken) { this.apiToken = apiToken; }
    public String getApiBaseUrl() { return apiBaseUrl; }
    public void setApiBaseUrl(String apiBaseUrl) { this.apiBaseUrl = apiBaseUrl; }
    public String getMembership() { return membership; }
    public void setMembership(String membership) { this.membership = membership; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
