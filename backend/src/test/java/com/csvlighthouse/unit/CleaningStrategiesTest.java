package com.csvlighthouse.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.csvlighthouse.cleaning.CompanyKeyStrategy;
import com.csvlighthouse.cleaning.DomainKeyStrategy;
import com.csvlighthouse.cleaning.DuplicateKey;
import com.csvlighthouse.cleaning.DuplicateKeyStrategy;
import com.csvlighthouse.cleaning.DuplicateStrategyFactory;
import com.csvlighthouse.cleaning.EmailKeyStrategy;
import com.csvlighthouse.cleaning.ExtractDomainTransformer;
import com.csvlighthouse.cleaning.FindReplaceTransformer;
import com.csvlighthouse.cleaning.RowTransformer;
import com.csvlighthouse.cleaning.StripTrackingParamsTransformer;
import com.csvlighthouse.common.exceptions.BadRequestException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class CleaningStrategiesTest {

    static Stream<DuplicateKeyStrategy> allStrategies() {
        return Stream.of(new DomainKeyStrategy(), new CompanyKeyStrategy(), new EmailKeyStrategy());
    }

    @ParameterizedTest
    @MethodSource("allStrategies")
    void strategyContract_handlesNullBlankAndMissingColumnsUniformly(DuplicateKeyStrategy strategy) {
        List<String> columns = List.of("Website", "Company", "Email");
        Map<String, String> blankData = new HashMap<>();
        blankData.put("Website", "   ");
        blankData.put("Company", "---");
        blankData.put("Email", "not-an-email");

        assertThat(strategy.keyOf(new HashMap<>(), columns)).isNull();
        assertThat(strategy.keyOf(blankData, columns)).isNull();
        assertThat(strategy.keyOf(Map.of("Other", "value"), List.of("Other"))).isNull();
    }

    static Stream<Arguments> strategyNormalizationCases() {
        return Stream.of(
                Arguments.of(new DomainKeyStrategy(), List.of("Website"),
                        Map.of("Website", "https://www.Example.COM:8443/path?a=1"), "example.com"),
                Arguments.of(new CompanyKeyStrategy(), List.of("Organization"),
                        Map.of("Organization", "  Acme, Inc. (USA)! "), "acmeincusa"),
                Arguments.of(new EmailKeyStrategy(), List.of("E-mail"),
                        Map.of("E-mail", "  Alice@ACME.com "), "alice@acme.com")
        );
    }

    @ParameterizedTest
    @MethodSource("strategyNormalizationCases")
    void strategyContract_normalizesValidKeys(DuplicateKeyStrategy strategy, List<String> columns,
                                              Map<String, String> data, String expectedKey) {
        assertThat(strategy.keyOf(data, columns)).isEqualTo(expectedKey);
    }

    @Test
    void factory_resolvesAllStrategiesAndRejectsMissingOnes() {
        DuplicateStrategyFactory full = new DuplicateStrategyFactory(
                List.of(new DomainKeyStrategy(), new CompanyKeyStrategy(), new EmailKeyStrategy()));

        assertThat(full.of(DuplicateKey.DOMAIN)).isInstanceOf(DomainKeyStrategy.class);
        assertThat(full.of(DuplicateKey.COMPANY)).isInstanceOf(CompanyKeyStrategy.class);
        assertThat(full.of(DuplicateKey.EMAIL)).isInstanceOf(EmailKeyStrategy.class);

        DuplicateStrategyFactory partial = new DuplicateStrategyFactory(List.of(new DomainKeyStrategy()));
        assertThatThrownBy(() -> partial.of(DuplicateKey.EMAIL))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported duplicate key");
    }

    static Stream<Arguments> transformerCases() {
        return Stream.of(
                Arguments.of(
                        new StripTrackingParamsTransformer(),
                        List.of("Website", "Notes"),
                        new LinkedHashMap<>(Map.of(
                                "Website", "https://acme.test/p?utm_source=x&keep=1&fbclid=abc#top",
                                "Notes", "utm_medium=plain-text"
                        )),
                        true,
                        Map.of(
                                "Website", "https://acme.test/p?keep=1#top",
                                "Notes", "utm_medium=plain-text"
                        )
                ),
                Arguments.of(
                        new ExtractDomainTransformer("Website", "Domain"),
                        List.of("Website", "Domain"),
                        new LinkedHashMap<>(Map.of("Website", "http://www.sub.acme.test/hello", "Domain", "")),
                        true,
                        Map.of("Website", "http://www.sub.acme.test/hello", "Domain", "sub.acme.test")
                ),
                Arguments.of(
                        new ExtractDomainTransformer("Website", "Domain"),
                        List.of("Website", "Domain"),
                        new LinkedHashMap<>(Map.of("Website", "https://acme.test", "Domain", "acme.test")),
                        false,
                        Map.of("Website", "https://acme.test", "Domain", "acme.test")
                ),
                Arguments.of(
                        new FindReplaceTransformer("inc.", "Corp", "Company", false),
                        List.of("Company", "Notes"),
                        new LinkedHashMap<>(Map.of("Company", "Acme Inc.", "Notes", "Another inc.")),
                        true,
                        Map.of("Company", "Acme Corp", "Notes", "Another inc.")
                ),
                Arguments.of(
                        new FindReplaceTransformer("Foo", "Bar", null, true),
                        List.of("A", "B"),
                        new LinkedHashMap<>(Map.of("A", "Foo", "B", "foo")),
                        true,
                        Map.of("A", "Bar", "B", "foo")
                )
        );
    }

    @ParameterizedTest
    @MethodSource("transformerCases")
    void rowTransformers_applyExpectedTransformations(RowTransformer transformer, List<String> columns,
                                                      Map<String, String> rowData, boolean expectedChanged,
                                                      Map<String, String> expectedData) {
        boolean changed = transformer.apply(rowData, columns);

        assertThat(changed).isEqualTo(expectedChanged);
        assertThat(rowData).containsExactlyInAnyOrderEntriesOf(expectedData);
    }
}
