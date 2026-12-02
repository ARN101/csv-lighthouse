package com.csvlighthouse.export;

import com.csvlighthouse.lead.entity.LeadRow;

/** Strategy pattern: each export mode is one interchangeable filter. */
public interface RowFilter {
    boolean accepts(LeadRow row);
}
