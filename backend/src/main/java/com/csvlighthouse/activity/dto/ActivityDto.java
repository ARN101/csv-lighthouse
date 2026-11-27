package com.csvlighthouse.activity.dto;

import java.time.Instant;

public record ActivityDto(Long id, String action, String details, Long userId, String userName,
                          Long fileId, Instant createdAt) {
}
