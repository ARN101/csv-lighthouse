package com.csvlighthouse.csv;

import java.util.List;
import java.util.Map;

/** Result of parsing: ordered column names and one map per data row. */
public record ParsedCsv(List<String> columns, List<Map<String, String>> rows) {
}
