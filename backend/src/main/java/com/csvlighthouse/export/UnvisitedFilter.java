package com.csvlighthouse.export;

import com.csvlighthouse.lead.entity.LeadRow;

public class UnvisitedFilter implements RowFilter {
    @Override
    public boolean accepts(LeadRow row) {
        return !row.isVisited();
    }
}
