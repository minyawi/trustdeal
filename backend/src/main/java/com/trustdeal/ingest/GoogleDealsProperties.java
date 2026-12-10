package com.trustdeal.ingest;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "trustdeal.sources.google")
public class GoogleDealsProperties {

    private boolean enabled = false;
    /** serper ou serpapi */
    private String provider = "serpapi";
    /** google (résultats web) ou google_shopping (fiches produit structurées). */
    private String engine = "google_shopping";
    /** Clé API SERP (depuis variable d'environnement). */
    private String apiKey;
    /** Requêtes à lancer. */
    private List<String> queries = new ArrayList<>(List.of(
            "smartphone promotion"
    ));
    private int maxResultsPerQuery = 10;
    private int maxPages = 20;
    private String country = "fr";
    private String locale = "fr";
    /** Filtre temporel Google (ex: qdr:d, qdr:w, qdr:m). */
    private String tbs = "qdr:w";
    /** Nombre max de résolutions d'URL marchande via SerpApi web (0 = désactivé). */
    private int maxUrlResolutions = 2;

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
    public String getTbs() { return tbs; }
    public void setTbs(String tbs) { this.tbs = tbs; }
    public String getEngine() { return engine; }
    public void setEngine(String engine) { this.engine = engine; }
    public int getMaxUrlResolutions() { return maxUrlResolutions; }
    public void setMaxUrlResolutions(int maxUrlResolutions) { this.maxUrlResolutions = maxUrlResolutions; }
}
