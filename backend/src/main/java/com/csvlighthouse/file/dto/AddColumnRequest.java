package com.csvlighthouse.file.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AddColumnRequest(@NotBlank @Size(max = 100) String name, String afterColumn) {
}
