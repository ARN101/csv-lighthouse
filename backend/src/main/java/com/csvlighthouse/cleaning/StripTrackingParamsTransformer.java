package com.csvlighthouse.cleaning;

import java.util.List;
import java.util.Map;

public class StripTrackingParamsTransformer implements RowTransformer {
    @Override
    public boolean apply(Map<String, String> data, List<String> columns) {
        boolean changed = false;
        for (Map.Entry<String, String> e : data.entrySet()) {
            String cleaned = UrlUtils.stripTracking(e.getValue());
            if (cleaned != null && !cleaned.equals(e.getValue())) {
                e.setValue(cleaned);
                changed = true;
            }
        }
        return changed;
    }
}
