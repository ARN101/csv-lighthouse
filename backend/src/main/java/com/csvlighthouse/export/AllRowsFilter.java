package com.csvlighthouse.export;

import com.csvlighthouse.lead.entity.LeadRow;

public class AllRowsFilter implements RowFilter {
    @Override
    public boolean accepts(LeadRow row) {
        return true;
    }
}
