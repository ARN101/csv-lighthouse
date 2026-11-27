package com.csvlighthouse.lead.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record BulkRequest(@NotEmpty @Size(max = 50000) List<Long> rowIds, @NotNull BulkAction action, String status) {
}
