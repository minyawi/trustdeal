package com.trustdeal.ingest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class AwinFeedListClient {

    private static final Logger log = LoggerFactory.getLogger(AwinFeedListClient.class);
    private final RestClient restClient = RestClient.create();

    public List<AwinFeedListEntry> fetch(String feedListUrl) {
        String body = restClient.get()
                .uri(java.net.URI.create(feedListUrl))
                .header(HttpHeaders.USER_AGENT, "TrustDeal/0.1 (Awin feedList)")
                .retrieve()
                .body(String.class);
        if (body == null || body.isBlank()) {
            return List.of();
        }
        return parse(body);
    }

    public List<AwinFeedListEntry> parse(String csv) {
        List<String[]> rows = parseCsv(csv, ',');
        if (rows.isEmpty()) return List.of();
        String[] header = rows.get(0);
        Map<String, Integer> idx = new LinkedHashMap<>();
        for (int i = 0; i < header.length; i++) idx.put(header[i].trim(), i);

        List<AwinFeedListEntry> out = new ArrayList<>();
        for (int i = 1; i < rows.size(); i++) {
            String[] r = rows.get(i);
            String url = get(r, idx, "URL");
            if (url == null || url.isBlank()) continue;
            out.add(new AwinFeedListEntry(
                    get(r, idx, "Advertiser ID"),
                    get(r, idx, "Advertiser Name"),
                    get(r, idx, "Primary Region"),
                    get(r, idx, "Membership Status"),
                    get(r, idx, "Feed ID"),
                    get(r, idx, "Feed Name"),
                    get(r, idx, "Language"),
                    get(r, idx, "Vertical"),
                    get(r, idx, "Last Imported"),
                    parseInt(get(r, idx, "No of products")),
                    url.trim()
            ));
        }
        return out;
    }

    public List<AwinFeedListEntry> select(List<AwinFeedListEntry> entries, AwinFeedListProperties props) {
        Set<String> langs = lowerSet(props.getLanguages());
        Set<String> regions = upperSet(props.getPrimaryRegions());
        Set<String> memberships = lowerSet(props.getMembershipStatuses());

        return entries.stream()
                .filter(e -> e.productCount() >= props.getMinProducts())
                .filter(e -> matchesLanguage(e.language(), langs))
                .filter(e -> regions.isEmpty() || regions.contains(upper(e.primaryRegion())))
                .filter(e -> memberships.isEmpty() || memberships.contains(lower(e.membershipStatus())))
                .limit(Math.max(0, props.getMaxFeeds()))
                .toList();
    }

    private boolean matchesLanguage(String value, Set<String> allowed) {
        if (allowed.isEmpty()) return true;
        String v = lower(value);
        if (v.isEmpty() || "all".equals(v)) return true;
        if (allowed.contains(v)) return true;
        // accept code/name variants (fr/french, en/english...)
        for (String a : allowed) {
            if (v.startsWith(a) || a.startsWith(v)) return true;
            if (("fr".equals(a) || "french".equals(a)) && (v.equals("fr") || v.equals("french") || v.equals("français") || v.equals("francais"))) return true;
            if (("en".equals(a) || "english".equals(a)) && (v.equals("en") || v.equals("english"))) return true;
        }
        return false;
    }

    private List<String[]> parseCsv(String content, char delimiter) {
        List<String[]> rows = new ArrayList<>();
        List<String> current = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < content.length(); i++) {
            char c = content.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < content.length() && content.charAt(i + 1) == '"') {
                        cell.append('"'); i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    cell.append(c);
                }
            } else {
                if (c == '"') {
                    inQuotes = true;
                } else if (c == delimiter) {
                    current.add(cell.toString()); cell.setLength(0);
                } else if (c == '\n') {
                    current.add(cell.toString()); cell.setLength(0);
                    rows.add(current.toArray(new String[0]));
                    current = new ArrayList<>();
                } else if (c == '\r') {
                    // ignore
                } else {
                    cell.append(c);
                }
            }
        }
        if (cell.length() > 0 || !current.isEmpty()) {
            current.add(cell.toString());
            rows.add(current.toArray(new String[0]));
        }
        return rows;
    }

    private String get(String[] row, Map<String, Integer> idx, String col) {
        Integer i = idx.get(col);
        if (i == null || i < 0 || i >= row.length) return null;
        String v = row[i];
        if (v == null) return null;
        String t = v.trim();
        return t.isEmpty() ? null : t;
    }

    private int parseInt(String v) {
        if (v == null) return 0;
        try { return Integer.parseInt(v.trim()); } catch (Exception e) { return 0; }
    }

    private Set<String> lowerSet(List<String> in) {
        if (in == null) return Set.of();
        return in.stream().filter(s -> s != null && !s.isBlank()).map(s -> s.toLowerCase(Locale.ROOT).trim()).collect(Collectors.toSet());
    }
    private Set<String> upperSet(List<String> in) {
        if (in == null) return Set.of();
        return in.stream().filter(s -> s != null && !s.isBlank()).map(s -> s.toUpperCase(Locale.ROOT).trim()).collect(Collectors.toSet());
    }
    private String lower(String v) { return v == null ? "" : v.toLowerCase(Locale.ROOT).trim(); }
    private String upper(String v) { return v == null ? "" : v.toUpperCase(Locale.ROOT).trim(); }
}
