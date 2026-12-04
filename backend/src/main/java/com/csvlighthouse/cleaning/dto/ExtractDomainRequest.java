package com.csvlighthouse.cleaning.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ExtractDomainRequest(@NotBlank String sourceColumn, @Size(max = 100) String targetColumn) {
}
