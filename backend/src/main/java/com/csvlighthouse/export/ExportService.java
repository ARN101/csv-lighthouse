package com.csvlighthouse.export;

import java.util.Set;

public interface ExportService {
    ExportResult export(Long fileId, Long userId, ExportMode mode, Set<Long> ids, String query);
}
