package com.csvlighthouse.cleaning;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class DomainKeyStrategy implements DuplicateKeyStrategy {
    @Override
    public DuplicateKey key() {
        return DuplicateKey.DOMAIN;
    }

    @Override
    public String keyOf(Map<String, String> data, List<String> columns) {
        String column = UrlUtils.findColumn(columns, "website", "domain", "url", "site");
        if (column == null) return null;
        String host = UrlUtils.extractHost(data.get(column));
        return host.isEmpty() ? null : host;
    }
}
