package com.csvlighthouse.csv;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Early hand-rolled RFC-4180 parser before switching to Apache Commons CSV adapter. */
public class LegacyCsvReader {

    public List<List<String>> readAll(InputStream in) throws IOException {
        List<List<String>> rows = new ArrayList<>();
        BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        while ((line = br.readLine()) != null) {
            if (!line.isBlank()) rows.add(parseLine(line));
        }
        return rows;
    }

    public List<String> parseLine(String line) {
        List<String> cols = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        cur.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    cur.append(c);
                }
            } else {
                if (c == '"') {
                    inQuotes = true;
                } else if (c == ',') {
                    cols.add(cur.toString().trim());
                    cur.setLength(0);
                } else {
                    cur.append(c);
                }
            }
        }
        cols.add(cur.toString().trim());
        return cols;
    }
}
