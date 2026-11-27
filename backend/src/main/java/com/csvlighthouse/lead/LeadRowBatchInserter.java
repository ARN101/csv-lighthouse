package com.csvlighthouse.lead;

import java.util.List;
import java.util.Map;

/** Fast bulk insert used when a CSV is uploaded. An interface so services can be unit tested. */
public interface LeadRowBatchInserter {
    void insertAll(Long fileId, List<Map<String, String>> rows, Long userId);
}
