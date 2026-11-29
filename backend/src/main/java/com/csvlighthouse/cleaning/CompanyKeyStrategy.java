package com.csvlighthouse.cleaning;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class CompanyKeyStrategy implements DuplicateKeyStrategy {
    @Override
    public DuplicateKey key() {
        return DuplicateKey.COMPANY;
    }

    @Override
    public String keyOf(Map<String, String> data, List<String> columns) {
        String column = UrlUtils.findColumn(columns, "company", "organization", "organisation", "business", "name");
        if (column == null) return null;
        String value = data.get(column);
        if (value == null) return null;
        String normalized = value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return normalized.isEmpty() ? null : normalized;
    }
}
