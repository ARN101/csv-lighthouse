package com.csvlighthouse.cleaning;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class EmailKeyStrategy implements DuplicateKeyStrategy {
    @Override
    public DuplicateKey key() {
        return DuplicateKey.EMAIL;
    }

    @Override
    public String keyOf(Map<String, String> data, List<String> columns) {
        String column = UrlUtils.findColumn(columns, "email", "e-mail", "mail");
        if (column == null) return null;
        String value = data.get(column);
        if (value == null) return null;
        String email = value.trim().toLowerCase(Locale.ROOT);
        return email.contains("@") ? email : null;
    }
}
