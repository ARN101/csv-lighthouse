package com.csvlighthouse.workspace.dto;

import jakarta.validation.constraints.NotBlank;

public record JoinRequest(@NotBlank String inviteCode) {
}
