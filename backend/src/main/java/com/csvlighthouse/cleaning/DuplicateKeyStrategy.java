package com.csvlighthouse.cleaning;

import java.util.List;
import java.util.Map;

/** Strategy pattern: how to compute the "same lead" key of a row. A new rule = a new class. */
public interface DuplicateKeyStrategy {
    DuplicateKey key();

    /** Normalized key for the row, or null when the row has no usable value (it is then never a duplicate). */
    String keyOf(Map<String, String> data, List<String> columns);
}
