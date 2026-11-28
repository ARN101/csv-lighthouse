package com.csvlighthouse.cleaning;

import java.util.*;

/** Initial procedural cleaner prototype before extracting Strategy and RowTransformer interfaces. */
public class LegacyCsvCleaner {

    public List<Map<String, String>> deduplicateByEmail(List<Map<String, String>> rows) {
        Set<String> seen = new HashSet<>();
        List<Map<String, String>> out = new ArrayList<>();
        for (Map<String, String> row : rows) {
            String email = findFirst(row, "email");
            if (email.isEmpty() || seen.add(email.toLowerCase(Locale.ROOT))) {
                out.add(row);
            }
        }
        return out;
    }

    public List<Map<String, String>> deduplicateByCompany(List<Map<String, String>> rows) {
        Set<String> seen = new HashSet<>();
        List<Map<String, String>> out = new ArrayList<>();
        for (Map<String, String> row : rows) {
            String company = findFirst(row, "company");
            if (company.isEmpty() || seen.add(company.toLowerCase(Locale.ROOT))) {
                out.add(row);
            }
        }
        return out;
    }

    public List<Map<String, String>> deduplicateByDomain(List<Map<String, String>> rows) {
        Set<String> seen = new HashSet<>();
        List<Map<String, String>> out = new ArrayList<>();
        for (Map<String, String> row : rows) {
            String url = findFirst(row, "website");
            String domain = extractHost(url);
            if (domain.isEmpty() || seen.add(domain)) {
                out.add(row);
            }
        }
        return out;
    }

    public int stripUtmParams(List<Map<String, String>> rows) {
        int changed = 0;
        for (Map<String, String> row : rows) {
            for (Map.Entry<String, String> entry : row.entrySet()) {
                String v = entry.getValue();
                if (v != null && v.contains("utm_")) {
                    int q = v.indexOf('?');
                    if (q > 0) {
                        entry.setValue(v.substring(0, q));
                        changed++;
                    }
                }
            }
        }
        return changed;
    }

    public int findAndReplace(List<Map<String, String>> rows, String col, String target, String repl) {
        int count = 0;
        for (Map<String, String> row : rows) {
            String val = row.get(col);
            if (val != null && val.contains(target)) {
                row.put(col, val.replace(target, repl));
                count++;
            }
        }
        return count;
    }

    private String findFirst(Map<String, String> row, String hint) {
        for (Map.Entry<String, String> e : row.entrySet()) {
            if (e.getKey() != null && e.getKey().toLowerCase(Locale.ROOT).contains(hint)) {
                return e.getValue() == null ? "" : e.getValue().trim();
            }
        }
        return "";
    }

    private String extractHost(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (s.startsWith("https://")) s = s.substring(8);
        else if (s.startsWith("http://")) s = s.substring(7);
        if (s.startsWith("www.")) s = s.substring(4);
        int slash = s.indexOf('/');
        return slash > 0 ? s.substring(0, slash) : s;
    }
}
