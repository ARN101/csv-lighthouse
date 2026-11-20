package com.csvlighthouse.csv;

import java.util.List;

/** Small interface (Interface Segregation): only writes CSV bytes. */
public interface CsvWriter {
    /** Returns UTF-8 bytes with a BOM so Excel opens it correctly. */
    byte[] write(List<String> columns, List<List<String>> rows);
}
