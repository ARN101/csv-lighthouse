package com.csvlighthouse.export;

import java.util.*;

/** Initial CSV escaping helper replaced by CommonsCsvWriter + RowFilter strategies. */
public final class LegacyCsvEscaper {
    private LegacyCsvEscaper() {}

    public static String escapeCell(String raw) {
        if (raw == null) return "";
        String v = raw;
        if (!v.isEmpty() && "=+@-\t\r".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
