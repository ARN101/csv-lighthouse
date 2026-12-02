package com.csvlighthouse.cleaning;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class FindReplaceTransformer implements RowTransformer {
    private final Pattern pattern;
    private final String replacement;
    private final String column;

    /** column == null means all columns. The find text is literal (not a regex). */
    public FindReplaceTransformer(String find, String replace, String column, boolean caseSensitive) {
        int flags = caseSensitive ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
        this.pattern = Pattern.compile(Pattern.quote(find), flags);
        this.replacement = Matcher.quoteReplacement(replace == null ? "" : replace);
        this.column = column;
    }

    @Override
    public boolean apply(Map<String, String> data, List<String> columns) {
        boolean changed = false;
        for (Map.Entry<String, String> e : data.entrySet()) {
            if (column != null && !column.equals(e.getKey())) continue;
            String value = e.getValue();
            if (value == null) continue;
            String result = pattern.matcher(value).replaceAll(replacement);
            if (!result.equals(value)) {
                e.setValue(result);
                changed = true;
            }
        }
        return changed;
    }
}
