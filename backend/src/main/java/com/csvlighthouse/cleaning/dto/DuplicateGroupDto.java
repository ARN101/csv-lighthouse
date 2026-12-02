package com.csvlighthouse.cleaning.dto;

import java.util.List;

public record DuplicateGroupDto(String key, List<Long> rowIds) {
}
