package com.csvlighthouse.lead.dto;

import java.time.Instant;
import java.util.Map;

public record RowDto(Long id, int position, Map<String, String> data, String status, boolean visited,
                     int version, Long updatedById, String updatedByName, Instant updatedAt, boolean deleted) {
}
