package com.csvlighthouse.cleaning.dto;

import java.util.List;

/** removable = rows that a purge would delete (every row except the first of each group). */
public record DuplicateScanDto(List<DuplicateGroupDto> groups, int removable) {
}
