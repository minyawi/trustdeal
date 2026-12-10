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
            "(smartphone OR ecouteurs OR \"aspirateur robot\" OR \"machine cafe\" OR baskets OR manteau OR \"valise cabine\" OR esim) (\"vente flash\" OR \"déstockage\" OR \"prix en baisse\" OR \"-25%\" OR \"-30%\" OR \"-40%\" OR \"-50%\") \"€\" (\"ajouter au panier\" OR \"en stock\") -intitle:\"code promo\" -intitle:\"coupon\" -intitle:\"comparateur\" -site:dealabs.com -site:ma-reduc.com -site:radins.com -site:poulpeo.com -site:igraal.com -site:idealo.fr -site:ledenicheur.fr -site:trustdeals.fr"
    ));
    private int maxResultsPerQuery = 20;
    private int maxPages = 30;
    private String country = "fr";
    private String locale = "fr";
    /** Filtre temporel Google (ex: qdr:d, qdr:w, qdr:m). */
    private String tbs = "qdr:w";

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
}
