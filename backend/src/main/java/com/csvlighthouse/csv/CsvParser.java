package com.csvlighthouse.csv;

import java.io.InputStream;

/** Our own small parser API. Services depend on this, not on a CSV library (Adapter pattern target). */
public interface CsvParser {
    ParsedCsv parse(InputStream input);
}
