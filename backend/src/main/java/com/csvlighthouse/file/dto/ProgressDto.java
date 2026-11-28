package com.csvlighthouse.file.dto;

import jakarta.validation.constraints.Min;

public record ProgressDto(@Min(0) int lastRowIndex) {
}
