package com.csvlighthouse.lead.dto;

import java.util.Map;

public record CreateRowRequest(Long afterRowId, Map<String, String> data) {
}
