package com.csvlighthouse.file;

import com.csvlighthouse.export.ExportMode;
import com.csvlighthouse.export.ExportResult;
import com.csvlighthouse.export.ExportService;
import com.csvlighthouse.file.dto.AddColumnRequest;
import com.csvlighthouse.file.dto.CsvFileDto;
import com.csvlighthouse.file.dto.ProgressDto;
import com.csvlighthouse.file.dto.UpdateFileRequest;
import com.csvlighthouse.security.CurrentUser;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class CsvFileController {

    private final CsvFileService service;
    private final ExportService exportService;
    private final CurrentUser currentUser;

    public CsvFileController(CsvFileService service, ExportService exportService, CurrentUser currentUser) {
        this.service = service;
        this.exportService = exportService;
        this.currentUser = currentUser;
    }

    @GetMapping("/api/workspaces/{workspaceId}/files")
    public List<CsvFileDto> list(@PathVariable Long workspaceId) {
        return service.list(workspaceId, currentUser.id());
    }

    @PostMapping(value = "/api/workspaces/{workspaceId}/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public CsvFileDto upload(@PathVariable Long workspaceId, @RequestParam("file") MultipartFile file) {
        return service.upload(workspaceId, currentUser.id(), file);
    }

    @GetMapping("/api/files/{fileId}")
    public CsvFileDto get(@PathVariable Long fileId) {
        return service.get(fileId, currentUser.id());
    }

    @PatchMapping("/api/files/{fileId}")
    public CsvFileDto update(@PathVariable Long fileId, @Valid @RequestBody UpdateFileRequest request) {
        return service.update(fileId, currentUser.id(), request);
    }

    @DeleteMapping("/api/files/{fileId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long fileId) {
        service.delete(fileId, currentUser.id());
    }

    @PostMapping("/api/files/{fileId}/columns")
    @ResponseStatus(HttpStatus.CREATED)
    public CsvFileDto addColumn(@PathVariable Long fileId, @Valid @RequestBody AddColumnRequest request) {
        return service.addColumn(fileId, currentUser.id(), request.name(), request.afterColumn());
    }

    @DeleteMapping("/api/files/{fileId}/columns/{name}")
    public CsvFileDto deleteColumn(@PathVariable Long fileId, @PathVariable String name) {
        return service.deleteColumn(fileId, currentUser.id(), name);
    }

    @GetMapping("/api/files/{fileId}/progress")
    public ProgressDto getProgress(@PathVariable Long fileId) {
        return new ProgressDto(service.getProgress(fileId, currentUser.id()));
    }

    @PutMapping("/api/files/{fileId}/progress")
    public ProgressDto saveProgress(@PathVariable Long fileId, @Valid @RequestBody ProgressDto body) {
        service.saveProgress(fileId, currentUser.id(), body.lastRowIndex());
        return body;
    }

    @GetMapping("/api/files/{fileId}/export")
    public ResponseEntity<byte[]> export(@PathVariable Long fileId,
                                         @RequestParam(defaultValue = "ALL") ExportMode mode,
                                         @RequestParam(required = false) List<Long> ids,
                                         @RequestParam(required = false) String q) {
        Set<Long> idSet = ids == null ? Set.of() : new HashSet<>(ids);
        ExportResult result = exportService.export(fileId, currentUser.id(), mode, idSet, q);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(result.fileName(), StandardCharsets.UTF_8).build().toString())
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(result.content());
    }
}
