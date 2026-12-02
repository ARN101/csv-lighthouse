package com.csvlighthouse.export;

import com.csvlighthouse.lead.entity.LeadRow;
import java.util.Locale;

/** Keeps rows where any cell contains the search text (case-insensitive). */
public class SearchFilter implements RowFilter {
    private final String needle;

    public SearchFilter(String query) {
        this.needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
    }

    @Override
    public boolean accepts(LeadRow row) {
        return needle.isEmpty() || row.getData().values().stream()
                .anyMatch(v -> v != null && v.toLowerCase(Locale.ROOT).contains(needle));
    }
}
