package com.csvlighthouse.cleaning;

import java.util.List;
import java.util.Map;

public class ExtractDomainTransformer implements RowTransformer {
    private final String sourceColumn;
    private final String targetColumn;

    public ExtractDomainTransformer(String sourceColumn, String targetColumn) {
        this.sourceColumn = sourceColumn;
        this.targetColumn = targetColumn;
    }

    @Override
    public boolean apply(Map<String, String> data, List<String> columns) {
        String domain = UrlUtils.extractHost(data.get(sourceColumn));
        String old = data.get(targetColumn);
        if (domain.equals(old == null ? "" : old)) {
            return false;
        }
        data.put(targetColumn, domain);
        return true;
    }
}
