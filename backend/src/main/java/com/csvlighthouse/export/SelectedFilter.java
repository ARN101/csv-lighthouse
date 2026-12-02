package com.csvlighthouse.export;

import com.csvlighthouse.lead.entity.LeadRow;
import java.util.Set;

public class SelectedFilter implements RowFilter {
    private final Set<Long> ids;

    public SelectedFilter(Set<Long> ids) {
        this.ids = ids;
    }

    @Override
    public boolean accepts(LeadRow row) {
        return row.getId() != null && ids.contains(row.getId());
    }
}
