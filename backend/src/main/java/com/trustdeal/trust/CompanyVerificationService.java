package com.trustdeal.trust;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
public class CompanyVerificationService {

    private static final Logger log = LoggerFactory.getLogger(CompanyVerificationService.class);
    private final RestClient restClient = RestClient.create();
    private final ObjectMapper mapper;

    public CompanyVerificationService(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public record CompanyMatch(String legalName, String siren, String siegeAddress, boolean active) {}

    public CompanyMatch findBestMatch(String name, String domain) {
        String query = pickQuery(name, domain);
        if (query == null) return null;
        try {
            String url = "https://recherche-entreprises.api.gouv.fr/search?q=" + URLEncoder.encode(query, StandardCharsets.UTF_8)
                    + "&page=1&per_page=5&etat_administratif=A";
            String body = restClient.get().uri(URI.create(url)).retrieve().body(String.class);
            JsonNode root = mapper.readTree(body);
            JsonNode results = root.path("results");
            if (!results.isArray()) return null;

            String wanted = normalize(name);
            CompanyMatch best = null;
            int bestScore = -1;
            for (JsonNode r : results) {
                String legal = text(r, "nom_raison_sociale");
                if (legal == null) legal = text(r, "nom_complet");
                String siren = text(r, "siren");
                if (legal == null || siren == null) continue;
                String siege = null;
                JsonNode siegeNode = r.path("siege");
                if (!siegeNode.isMissingNode()) {
                    siege = firstNonBlank(text(siegeNode, "adresse"), text(siegeNode, "libelle_commune"));
                }
                int score = score(wanted, normalize(legal), normalize(text(r, "nom_complet")));
                if (score > bestScore) {
                    bestScore = score;
                    best = new CompanyMatch(legal, siren, siege, "A".equalsIgnoreCase(text(r, "etat_administratif")));
                }
            }
            // seuil minimal pour éviter faux positifs
            if (best != null && bestScore < 40) return null;
            return best;
        } catch (Exception e) {
            log.debug("Vérification entreprise échouée pour {}: {}", name, e.toString());
            return null;
        }
    }

    private int score(String wanted, String legal, String full) {
        if (wanted == null || wanted.isBlank()) return 0;
        if (wanted.equals(legal) || wanted.equals(full)) return 100;
        if (legal != null && (legal.contains(wanted) || wanted.contains(legal))) return 80;
        if (full != null && (full.contains(wanted) || wanted.contains(full))) return 70;
        // token overlap
        String[] wt = wanted.split(" ");
        int hits = 0;
        for (String w : wt) {
            if (w.length() < 3) continue;
            if ((legal != null && legal.contains(w)) || (full != null && full.contains(w))) hits++;
        }
        return hits * 15;
    }

    private String pickQuery(String name, String domain) {
        String n = clean(name);
        if (n != null && n.length() >= 3 && !n.toLowerCase(Locale.ROOT).contains("merchant")) return n;
        String d = clean(domain);
        if (d == null) return null;
        d = d.toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
        d = d.replaceAll("\\.(fr|com|net|org|io)$", "").replace('-', ' ').replace('.', ' ').trim();
        return d.length() >= 3 ? d : null;
    }

    private String normalize(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9àâçéèêëîïôûùüÿñæœ ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private String clean(String s) {
        if (s == null) return null;
        String v = s.trim();
        return v.isEmpty() ? null : v;
    }

    private String text(JsonNode node, String field) {
        if (node == null) return null;
        JsonNode v = node.get(field);
        if (v == null || v.isNull() || v.isMissingNode()) return null;
        String s = v.asText();
        return (s == null || s.isBlank() || "null".equals(s)) ? null : s.trim();
    }

    private String firstNonBlank(String... values) {
        if (values == null) return null;
        for (String v : values) if (v != null && !v.isBlank()) return v;
        return null;
    }
}
