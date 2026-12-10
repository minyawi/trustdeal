package com.trustdeal.ingest;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "trustdeal.sources.google")
public class GoogleDealsProperties {

    private boolean enabled = false;
    /** serper ou serpapi */
    private String provider = "serper";
    /** Clé API SERP (depuis variable d'environnement). */
    private String apiKey;
    /** Requêtes Google à lancer. */
    private List<String> queries = new ArrayList<>(List.of(
            "code promo aujourd'hui France",
            "promotions exceptionnelles site marchand",
            "offres flash high tech",
            "bons plans high tech",
            "promotion chaussures code réduction",
            "soldes électroménager promotion"
    ));
    private int maxResultsPerQuery = 10;
    private int maxPages = 30;
    private String country = "fr";
    private String locale = "fr";

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }
    public List<String> getQueries() { return queries; }
    public void setQueries(List<String> queries) { this.queries = queries; }
    public int getMaxResultsPerQuery() { return maxResultsPerQuery; }
    public void setMaxResultsPerQuery(int maxResultsPerQuery) { this.maxResultsPerQuery = maxResultsPerQuery; }
    public int getMaxPages() { return maxPages; }
    public void setMaxPages(int maxPages) { this.maxPages = maxPages; }
    public String getCountry() { return country; }
    public void setCountry(String country) { this.country = country; }
    public String getLocale() { return locale; }
    public void setLocale(String locale) { this.locale = locale; }
}
