package com.csvlighthouse.cleaning;

import com.csvlighthouse.cleaning.dto.CleanResultDto;
import com.csvlighthouse.cleaning.dto.DuplicateRequest;
import com.csvlighthouse.cleaning.dto.DuplicateScanDto;
import com.csvlighthouse.cleaning.dto.ExtractDomainRequest;
import com.csvlighthouse.cleaning.dto.FindReplaceRequest;
import com.csvlighthouse.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/files/{fileId}/clean")
public class CleaningController {

    private final CleaningService service;
    private final CurrentUser currentUser;

    public CleaningController(CleaningService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @PostMapping("/duplicates/scan")
    public DuplicateScanDto scan(@PathVariable Long fileId, @Valid @RequestBody DuplicateRequest request) {
        return service.scanDuplicates(fileId, currentUser.id(), request.key());
    }

    @PostMapping("/duplicates/purge")
    public CleanResultDto purge(@PathVariable Long fileId, @Valid @RequestBody DuplicateRequest request) {
        return service.purgeDuplicates(fileId, currentUser.id(), request.key());
    }

    @PostMapping("/strip-tracking")
    public CleanResultDto stripTracking(@PathVariable Long fileId) {
        return service.stripTracking(fileId, currentUser.id());
    }

    @PostMapping("/extract-domain")
    public CleanResultDto extractDomain(@PathVariable Long fileId, @Valid @RequestBody ExtractDomainRequest request) {
        return service.extractDomain(fileId, currentUser.id(), request);
    }

    @PostMapping("/find-replace")
    public CleanResultDto findReplace(@PathVariable Long fileId, @Valid @RequestBody FindReplaceRequest request) {
        return service.findReplace(fileId, currentUser.id(), request);
    }
}
