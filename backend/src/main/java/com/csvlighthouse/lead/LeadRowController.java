package com.csvlighthouse.lead;

import com.csvlighthouse.lead.dto.BulkRequest;
import com.csvlighthouse.lead.dto.BulkResultDto;
import com.csvlighthouse.lead.dto.ChangesDto;
import com.csvlighthouse.lead.dto.CreateRowRequest;
import com.csvlighthouse.lead.dto.RowDto;
import com.csvlighthouse.lead.dto.UpdateRowRequest;
import com.csvlighthouse.security.CurrentUser;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
public class LeadRowController {

    private final LeadRowService service;
    private final CurrentUser currentUser;

    public LeadRowController(LeadRowService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @GetMapping("/api/files/{fileId}/rows")
    public List<RowDto> list(@PathVariable Long fileId) {
        return service.list(fileId, currentUser.id());
    }

    @GetMapping("/api/files/{fileId}/rows/changes")
    public ChangesDto changes(@PathVariable Long fileId, @RequestParam Instant since) {
        return service.changes(fileId, currentUser.id(), since);
    }

    @PostMapping("/api/files/{fileId}/rows")
    @ResponseStatus(HttpStatus.CREATED)
    public RowDto create(@PathVariable Long fileId, @RequestBody CreateRowRequest request) {
        return service.create(fileId, currentUser.id(), request);
    }

    @PatchMapping("/api/rows/{rowId}")
    public RowDto update(@PathVariable Long rowId, @Valid @RequestBody UpdateRowRequest request) {
        return service.update(rowId, currentUser.id(), request);
    }

    @PostMapping("/api/files/{fileId}/rows/bulk")
    public BulkResultDto bulk(@PathVariable Long fileId, @Valid @RequestBody BulkRequest request) {
        return service.bulk(fileId, currentUser.id(), request);
    }
}
