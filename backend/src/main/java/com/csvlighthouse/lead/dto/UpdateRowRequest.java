package com.csvlighthouse.lead.dto;

import jakarta.validation.constraints.NotNull;
import java.util.Map;

/** status: HOT | FOLLOW_UP | DISQUALIFIED | NONE (clears the status). Missing fields stay unchanged. */
public record UpdateRowRequest(@NotNull Integer version, Map<String, String> data, String status, Boolean visited) {
}
