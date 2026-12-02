package com.csvlighthouse.cleaning;

import java.util.List;
import java.util.Map;

/** One cleanup step applied to a row's data. */
public interface RowTransformer {
    /** Changes the map in place and returns true if anything changed. */
    boolean apply(Map<String, String> data, List<String> columns);
}
