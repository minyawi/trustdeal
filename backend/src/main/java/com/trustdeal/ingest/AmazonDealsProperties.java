package com.trustdeal.ingest;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "trustdeal.sources.amazon")
public class AmazonDealsProperties {

    private boolean enabled = false;
    /** Clé SerpApi (sinon fallback env SERPAPI_API_KEY). */
    private String apiKey;
    private String domain = "amazon.fr";
    private List<String> queries = new ArrayList<>(List.of("smartphone promo"));
    private int maxResultsPerQuery = 10;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }
    public String getDomain() { return domain; }
    public void setDomain(String domain) { this.domain = domain; }
    public List<String> getQueries() { return queries; }
    public void setQueries(List<String> queries) { this.queries = queries; }
    public int getMaxResultsPerQuery() { return maxResultsPerQuery; }
    public void setMaxResultsPerQuery(int maxResultsPerQuery) { this.maxResultsPerQuery = maxResultsPerQuery; }
}
