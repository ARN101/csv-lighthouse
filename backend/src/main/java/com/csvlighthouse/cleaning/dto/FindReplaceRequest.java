package com.csvlighthouse.cleaning.dto;

import jakarta.validation.constraints.NotEmpty;

public record FindReplaceRequest(@NotEmpty String find, String replace, String column, boolean caseSensitive) {
}
