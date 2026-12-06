package com.csvlighthouse.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.csvlighthouse.common.exceptions.BadRequestException;
import com.csvlighthouse.csv.CommonsCsvParserAdapter;
import com.csvlighthouse.csv.CommonsCsvWriter;
import com.csvlighthouse.csv.ParsedCsv;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CsvAdapterTest {

    private final CommonsCsvParserAdapter parser = new CommonsCsvParserAdapter();
    private final CommonsCsvWriter writer = new CommonsCsvWriter();

    private ByteArrayInputStream utf8(String content) {
        return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void parse_stripsUtf8BomAndParsesColumnsAndRows() {
        String csv = "\uFEFFCompany,Website,Email\nAcme,https://acme.test,hi@acme.test\n";

        ParsedCsv result = parser.parse(utf8(csv));

        assertThat(result.columns()).containsExactly("Company", "Website", "Email");
        assertThat(result.rows()).containsExactly(
                Map.of("Company", "Acme", "Website", "https://acme.test", "Email", "hi@acme.test")
        );
    }

    @Test
    void parse_autoDetectsSemicolonAndTabDelimiters() {
        String semicolonCsv = "Company;City;Country\nAcme;Dhaka;BD\n";
        String tabCsv = "Company\tCity\tCountry\nBeta\tLondon\tUK\n";

        ParsedCsv semiResult = parser.parse(utf8(semicolonCsv));
        ParsedCsv tabResult = parser.parse(utf8(tabCsv));

        assertThat(semiResult.columns()).containsExactly("Company", "City", "Country");
        assertThat(semiResult.rows()).containsExactly(
                Map.of("Company", "Acme", "City", "Dhaka", "Country", "BD")
        );
        assertThat(tabResult.columns()).containsExactly("Company", "City", "Country");
        assertThat(tabResult.rows()).containsExactly(
                Map.of("Company", "Beta", "City", "London", "Country", "UK")
        );
    }

    @Test
    void parse_deduplicatesAndFillsBlankHeadersAndPadsShortRows() {
        String csv = "Name, ,Name,name\nAcme,OnlyTwo\n";

        ParsedCsv result = parser.parse(utf8(csv));

        assertThat(result.columns()).containsExactly("Name", "Column 2", "Name (2)", "name (3)");
        assertThat(result.rows()).hasSize(1);
        assertThat(result.rows().get(0))
                .containsEntry("Name", "Acme")
                .containsEntry("Column 2", "OnlyTwo")
                .containsEntry("Name (2)", "")
                .containsEntry("name (3)", "");
    }

    @Test
    void parse_rejectsBlankOrEmptyInput() {
        assertThatThrownBy(() -> parser.parse(utf8("\uFEFF   \n  ")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("empty");
    }

    @Test
    void write_addsUtf8BomAndNeutralizesSpreadsheetFormulas() {
        List<String> columns = List.of("Company", "=Header", "Note");
        List<List<String>> rows = List.of(
                List.of("=CMD()", "+123", "-456"),
                List.of("@SUM(A1)", "Normal", "")
        );

        byte[] bytes = writer.write(columns, rows);
        String text = new String(bytes, StandardCharsets.UTF_8);

        assertThat(text).startsWith("\uFEFF");
        assertThat(text).contains("'=Header");
        assertThat(text).contains("'=CMD()");
        assertThat(text).contains("'+123");
        assertThat(text).contains("'-456");
        assertThat(text).contains("'@SUM(A1)");
        assertThat(text).contains("Normal");
    }

    @Test
    void writeThenParse_preservesColumnsAndNeutralizedValues() {
        List<String> columns = List.of("Company", "Note");
        List<List<String>> rows = List.of(
                List.of("Acme", "=1+1"),
                List.of("Beta", "Safe value")
        );

        byte[] written = writer.write(columns, rows);
        ParsedCsv parsed = parser.parse(new ByteArrayInputStream(written));

        assertThat(parsed.columns()).containsExactly("Company", "Note");
        assertThat(parsed.rows()).containsExactly(
                Map.of("Company", "Acme", "Note", "'=1+1"),
                Map.of("Company", "Beta", "Note", "Safe value")
        );
    }
}
