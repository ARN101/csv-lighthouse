package com.csvlighthouse.lead.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** What the 5-second poller receives. */
public record ChangesDto(Instant serverTime, List<String> columns, Map<String, Object> settings,
                         List<RowDto> rows, List<Long> deletedIds) {
}
