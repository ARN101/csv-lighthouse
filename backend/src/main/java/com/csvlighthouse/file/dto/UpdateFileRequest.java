package com.csvlighthouse.file.dto;

import jakarta.validation.constraints.Size;
import java.util.Map;

public record UpdateFileRequest(@Size(min = 1, max = 200) String fileName, Map<String, Object> settings) {
}
