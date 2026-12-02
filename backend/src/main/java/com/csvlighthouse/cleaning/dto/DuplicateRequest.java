package com.csvlighthouse.cleaning.dto;

import com.csvlighthouse.cleaning.DuplicateKey;
import jakarta.validation.constraints.NotNull;

public record DuplicateRequest(@NotNull DuplicateKey key) {
}
