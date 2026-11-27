package com.csvlighthouse.csv;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.stereotype.Component;

@Component
public class CommonsCsvWriter implements CsvWriter {

    @Override
    public byte[] write(List<String> columns, List<List<String>> rows) {
        StringWriter out = new StringWriter();
        out.write('\uFEFF');
        try (CSVPrinter printer = new CSVPrinter(out, CSVFormat.DEFAULT)) {
            printer.printRecord(columns.stream().map(CommonsCsvWriter::safe).toList());
            for (List<String> row : rows) {
                printer.printRecord(row.stream().map(CommonsCsvWriter::safe).toList());
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not write CSV", e);
        }
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** Stops spreadsheet formula injection: a cell that starts with = + - @ gets a leading quote. */
    static String safe(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        char first = value.charAt(0);
        return (first == '=' || first == '+' || first == '-' || first == '@') ? "'" + value : value;
    }
}
