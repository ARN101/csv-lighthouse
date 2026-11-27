package com.csvlighthouse.lead;

import com.csvlighthouse.lead.dto.BulkRequest;
import com.csvlighthouse.lead.dto.BulkResultDto;
import com.csvlighthouse.lead.dto.ChangesDto;
import com.csvlighthouse.lead.dto.CreateRowRequest;
import com.csvlighthouse.lead.dto.RowDto;
import com.csvlighthouse.lead.dto.UpdateRowRequest;
import java.time.Instant;
import java.util.List;

public interface LeadRowService {
    List<RowDto> list(Long fileId, Long userId);
    ChangesDto changes(Long fileId, Long userId, Instant since);
    RowDto create(Long fileId, Long userId, CreateRowRequest request);
    RowDto update(Long rowId, Long userId, UpdateRowRequest request);
    BulkResultDto bulk(Long fileId, Long userId, BulkRequest request);
}
