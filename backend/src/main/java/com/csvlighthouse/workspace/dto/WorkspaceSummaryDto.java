package com.csvlighthouse.workspace.dto;

import java.time.Instant;

public record WorkspaceSummaryDto(Long id, String name, String role, long memberCount, Instant createdAt) {
}
