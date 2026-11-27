package com.csvlighthouse.csv;

import com.csvlighthouse.common.exceptions.BadRequestException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

/** Adapter pattern: adapts Apache Commons CSV to our CsvParser interface. */
@Component
public class CommonsCsvParserAdapter implements CsvParser {

    @Override
    public ParsedCsv parse(InputStream input) {
        String text;
        try {
            text = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new BadRequestException("Could not read the file");
        }
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        if (text.isBlank()) {
            throw new BadRequestException("The CSV file is empty");
        }
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setDelimiter(detectDelimiter(text)).setIgnoreEmptyLines(true).build();
        try (CSVParser parser = CSVParser.parse(new StringReader(text), format)) {
            List<CSVRecord> records = parser.getRecords();
            if (records.isEmpty()) {
                throw new BadRequestException("The CSV file has no header row");
            }
            List<String> columns = cleanHeader(records.get(0));
            List<Map<String, String>> rows = new ArrayList<>(records.size() - 1);
            for (int i = 1; i < records.size(); i++) {
                CSVRecord rec = records.get(i);
                Map<String, String> row = new LinkedHashMap<>();
                for (int c = 0; c < columns.size(); c++) {
                    row.put(columns.get(c), c < rec.size() ? rec.get(c) : "");
                }
                rows.add(row);
            }
            return new ParsedCsv(columns, rows);
        } catch (IOException | UncheckedIOException | IllegalArgumentException e) {
            throw new BadRequestException("Invalid CSV: " + e.getMessage());
        }
    }

    /** Header names must be unique and not blank, otherwise the row maps would collide. */
    private List<String> cleanHeader(CSVRecord header) {
        List<String> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < header.size(); i++) {
            String name = header.get(i).trim();
            if (name.isEmpty()) {
                name = "Column " + (i + 1);
            }
            String unique = name;
            int n = 2;
            while (!seen.add(unique.toLowerCase())) {
                unique = name + " (" + n++ + ")";
            }
            result.add(unique);
        }
        return result;
    }

    private char detectDelimiter(String text) {
        int end = text.indexOf('\n');
        String first = end < 0 ? text : text.substring(0, end);
        char best = ',';
        long bestCount = first.chars().filter(ch -> ch == ',').count();
        for (char candidate : new char[]{';', '\t'}) {
            long count = first.chars().filter(ch -> ch == candidate).count();
            if (count > bestCount) {
                best = candidate;
                bestCount = count;
            }
        }
        return best;
    }
}
