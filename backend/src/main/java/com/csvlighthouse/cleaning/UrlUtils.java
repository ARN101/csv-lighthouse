package com.csvlighthouse.cleaning;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Pure helpers for URLs and column lookup. No Spring, easy to test. */
public final class UrlUtils {

    private static final Pattern SCHEME = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*://");
    private static final Set<String> TRACKING_EXACT = Set.of("fbclid", "gclid", "msclkid", "dclid", "yclid",
            "igshid", "mc_cid", "mc_eid", "_hsenc", "_hsmi", "mkt_tok", "ref_src");

    private UrlUtils() { }

    /** true for values that look like a web address (http://, https:// or www.). */
    public static boolean looksLikeUrl(String value) {
        if (value == null) return false;
        String v = value.trim().toLowerCase(Locale.ROOT);
        return v.startsWith("http://") || v.startsWith("https://") || v.startsWith("www.");
    }

    /** "https://www.Example.com/path?x=1" -> "example.com". Returns "" if there is no host. */
    public static String extractHost(String raw) {
        if (raw == null) return "";
        String v = raw.trim();
        if (v.isEmpty()) return "";
        v = SCHEME.matcher(v).replaceFirst("");
        int end = v.length();
        for (char stop : new char[]{'/', '?', '#', ' '}) {
            int i = v.indexOf(stop);
            if (i >= 0 && i < end) end = i;
        }
        v = v.substring(0, end).toLowerCase(Locale.ROOT);
        int at = v.lastIndexOf('@');
        if (at >= 0) v = v.substring(at + 1);
        int colon = v.indexOf(':');
        if (colon >= 0) v = v.substring(0, colon);
        if (v.startsWith("www.")) v = v.substring(4);
        return v.contains(".") ? v : "";
    }

    /** Removes utm_* and common click-id parameters from a URL, keeping everything else untouched. */
    public static String stripTracking(String url) {
        if (!looksLikeUrl(url)) return url;
        int q = url.indexOf('?');
        if (q < 0) return url;
        int hash = url.indexOf('#', q);
        String fragment = hash < 0 ? "" : url.substring(hash);
        String query = url.substring(q + 1, hash < 0 ? url.length() : hash);
        String kept = List.of(query.split("&")).stream()
                .filter(p -> !p.isEmpty() && !isTracking(p))
                .collect(Collectors.joining("&"));
        return url.substring(0, q) + (kept.isEmpty() ? "" : "?" + kept) + fragment;
    }

    private static boolean isTracking(String param) {
        int eq = param.indexOf('=');
        String name = (eq < 0 ? param : param.substring(0, eq)).toLowerCase(Locale.ROOT);
        return name.startsWith("utm_") || TRACKING_EXACT.contains(name);
    }

    /** First column whose name contains one of the hints (case-insensitive), or null. */
    public static String findColumn(List<String> columns, String... hints) {
        for (String hint : hints) {
            for (String c : columns) {
                if (c.toLowerCase(Locale.ROOT).contains(hint)) return c;
            }
        }
        return null;
    }
}
