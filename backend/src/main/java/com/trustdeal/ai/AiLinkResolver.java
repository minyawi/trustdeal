package com.trustdeal.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Résout la meilleure URL produit marchande à partir de candidats réels.
 * L'IA ne génère jamais d'URL : elle choisit uniquement parmi les candidats fournis.
 */
@Service
public class AiLinkResolver {

    private static final Logger log = LoggerFactory.getLogger(AiLinkResolver.class);

    private final RestClient restClient;
    private final ObjectMapper mapper;

    @Value("${trustdeal.ai.link-resolver.enabled:true}")
    private boolean enabled;

    @Value("${trustdeal.ai.link-resolver.api-key:${trustdeal.ai.api-key:}}")
    private String apiKey;

    @Value("${trustdeal.ai.link-resolver.base-url:${trustdeal.ai.base-url:https://api.openai.com/v1}}")
    private String baseUrl;

    @Value("${trustdeal.ai.link-resolver.model:${trustdeal.ai.model:gpt-4o-mini}}")
    private String model;

    @Value("${trustdeal.ai.link-resolver.max-output-tokens:120}")
    private int maxOutputTokens;

    public AiLinkResolver(RestClient.Builder builder, ObjectMapper mapper) {
        this.restClient = builder.build();
        this.mapper = mapper;
    }

    public boolean isEnabled() {
        return enabled && apiKey != null && !apiKey.isBlank();
    }

    public String pickBestUrl(String title, String merchantName, String expectedDomain, List<String> candidates) {
        if (!isEnabled() || candidates == null || candidates.isEmpty()) return null;
        List<String> clean = sanitizeCandidates(candidates, expectedDomain);
        if (clean.isEmpty()) return null;
        if (clean.size() == 1) return clean.get(0);

        try {
            String prompt = buildPrompt(title, merchantName, expectedDomain, clean);
            Map<?, ?> response = restClient.post()
                    .uri(baseUrl + "/chat/completions")
                    .header("Authorization", "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "model", model,
                            "temperature", 0,
                            "max_tokens", maxOutputTokens,
                            "messages", List.of(
                                    Map.of("role", "system", "content",
                                            "Tu choisis l'URL produit la plus pertinente. "
                                                    + "Tu DOIS répondre uniquement en JSON compact: {\"url\":\"...\"} ou {\"url\":null}. "
                                                    + "N'invente jamais d'URL. Choisis uniquement une URL de la liste."),
                                    Map.of("role", "user", "content", prompt)
                            )
                    ))
                    .retrieve()
                    .body(Map.class);
            String content = extractContent(response);
            String picked = extractUrl(content);
            if (picked == null) return null;
            // sécurité: n'accepter qu'une URL candidate connue
            for (String c : clean) {
                if (c.equals(picked)) return c;
            }
            // accepte si même URL normalisée
            for (String c : clean) {
                if (normalize(c).equals(normalize(picked))) return c;
            }
            log.debug("AI link resolver a proposé une URL hors candidats, ignorée");
            return null;
        } catch (Exception e) {
            log.debug("AI link resolver indisponible: {}", e.toString());
            return null;
        }
    }

    private List<String> sanitizeCandidates(List<String> candidates, String expectedDomain) {
        Set<String> seen = new LinkedHashSet<>();
        List<String> out = new ArrayList<>();
        for (String c : candidates) {
            if (c == null || c.isBlank()) continue;
            try {
                URI uri = URI.create(c.trim());
                String scheme = uri.getScheme();
                String host = uri.getHost();
                if (host == null || scheme == null) continue;
                if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) continue;
                String h = host.toLowerCase(Locale.ROOT);
                if (h.contains("google.")) continue;
                if (expectedDomain != null && !expectedDomain.isBlank()) {
                    String ed = expectedDomain.toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
                    // on garde en priorité le domaine attendu, mais on ne force pas si absent
                }
                String norm = c.trim();
                if (seen.add(norm)) out.add(norm);
            } catch (Exception ignored) {
            }
            if (out.size() >= 8) break;
        }
        // privilégie le domaine attendu
        if (expectedDomain != null && !expectedDomain.isBlank()) {
            String ed = expectedDomain.toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
            List<String> preferred = new ArrayList<>();
            List<String> rest = new ArrayList<>();
            for (String u : out) {
                String h = hostOf(u);
                if (h != null && (h.equals(ed) || h.endsWith("." + ed) || ed.endsWith("." + h))) preferred.add(u);
                else rest.add(u);
            }
            if (!preferred.isEmpty()) {
                preferred.addAll(rest);
                return preferred;
            }
        }
        return out;
    }

    private String buildPrompt(String title, String merchantName, String expectedDomain, List<String> candidates) {
        StringBuilder sb = new StringBuilder();
        sb.append("Produit: ").append(safe(title)).append("\n");
        sb.append("Marchand: ").append(safe(merchantName)).append("\n");
        if (expectedDomain != null && !expectedDomain.isBlank()) sb.append("Domaine attendu: ").append(expectedDomain).append("\n");
        sb.append("Candidats (choisis 1 URL):\n");
        for (int i = 0; i < candidates.size(); i++) {
            sb.append(i + 1).append(". ").append(candidates.get(i)).append("\n");
        }
        return sb.toString();
    }

    private String extractContent(Map<?, ?> response) {
        if (response == null) return null;
        if (response.get("choices") instanceof List<?> choices && !choices.isEmpty()) {
            Object first = choices.get(0);
            if (first instanceof Map<?, ?> choice && choice.get("message") instanceof Map<?, ?> message) {
                Object content = message.get("content");
                return content == null ? null : String.valueOf(content);
            }
        }
        return null;
    }

    private String extractUrl(String content) {
        if (content == null || content.isBlank()) return null;
        String s = content.trim();
        // try JSON
        try {
            JsonNode node = mapper.readTree(s);
            JsonNode url = node.get("url");
            if (url == null || url.isNull()) return null;
            String v = url.asText();
            return (v == null || v.isBlank() || "null".equalsIgnoreCase(v)) ? null : v.trim();
        } catch (Exception ignored) {
        }
        // fallback: extract http(s) URL
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("https?://[^\\s\"'}]+").matcher(s);
        if (m.find()) return m.group(0);
        return null;
    }

    private String hostOf(String url) {
        try { return URI.create(url).getHost() == null ? null : URI.create(url).getHost().toLowerCase(Locale.ROOT); }
        catch (Exception e) { return null; }
    }

    private String normalize(String url) {
        if (url == null) return "";
        return url.trim().replaceAll("/+$", "");
    }

    private String safe(String s) { return s == null ? "" : s.replaceAll("\\s+", " ").trim(); }
}
