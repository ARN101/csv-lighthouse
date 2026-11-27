package com.csvlighthouse.file.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record CsvFileDto(Long id, Long workspaceId, String fileName, List<String> columns,
                         Map<String, Object> settings, int rowCount, Long uploadedById,
                         String uploadedByName, Instant uploadedAt, Instant updatedAt) {
}
