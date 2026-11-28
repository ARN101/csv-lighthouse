package com.csvlighthouse.workspace.dto;

import java.time.Instant;

public record MemberDto(Long userId, String name, String email, String role, Instant joinedAt) {
}
