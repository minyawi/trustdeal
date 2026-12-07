package com.trustdeal.ingest;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "trustdeal.sources.awin.feed-list")
public class AwinFeedListProperties {

    /** Active la découverte automatique via feedList. */
    private boolean enabled = false;

    /** URL complète du feedList (contient la clé datafeed). Préférer une variable d'env. */
    private String url;

    /** Nombre max de flux importés par exécution (sécurité). */
    private int maxFeeds = 3;

    /** Filtre langues (ex: fr,en). Vide = pas de filtre. */
    private List<String> languages = new ArrayList<>(List.of("fr"));

    /** Filtre régions primaires (ex: FR,BE). Vide = pas de filtre. */
    private List<String> primaryRegions = new ArrayList<>();

    /** Filtre statut adhésion (active, joined). Vide = pas de filtre. */
    private List<String> membershipStatuses = new ArrayList<>(List.of("active", "joined"));

    /** Formats acceptés (Awin, Google). Vide = pas de filtre. */
    private List<String> formats = new ArrayList<>();

    /** Ne garder que les flux ayant au moins ce nombre de produits. */
    private int minProducts = 1;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }
    public int getMaxFeeds() { return maxFeeds; }
    public void setMaxFeeds(int maxFeeds) { this.maxFeeds = maxFeeds; }
    public List<String> getLanguages() { return languages; }
    public void setLanguages(List<String> languages) { this.languages = languages; }
    public List<String> getPrimaryRegions() { return primaryRegions; }
    public void setPrimaryRegions(List<String> primaryRegions) { this.primaryRegions = primaryRegions; }
    public List<String> getMembershipStatuses() { return membershipStatuses; }
    public void setMembershipStatuses(List<String> membershipStatuses) { this.membershipStatuses = membershipStatuses; }
    public List<String> getFormats() { return formats; }
    public void setFormats(List<String> formats) { this.formats = formats; }
    public int getMinProducts() { return minProducts; }
    public void setMinProducts(int minProducts) { this.minProducts = minProducts; }
}
