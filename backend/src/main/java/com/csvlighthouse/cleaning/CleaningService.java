package com.csvlighthouse.cleaning;

import com.csvlighthouse.cleaning.dto.CleanResultDto;
import com.csvlighthouse.cleaning.dto.DuplicateScanDto;
import com.csvlighthouse.cleaning.dto.ExtractDomainRequest;
import com.csvlighthouse.cleaning.dto.FindReplaceRequest;

/** Facade: one simple method per cleaning action. */
public interface CleaningService {
    DuplicateScanDto scanDuplicates(Long fileId, Long userId, DuplicateKey key);
    CleanResultDto purgeDuplicates(Long fileId, Long userId, DuplicateKey key);
    CleanResultDto stripTracking(Long fileId, Long userId);
    CleanResultDto extractDomain(Long fileId, Long userId, ExtractDomainRequest request);
    CleanResultDto findReplace(Long fileId, Long userId, FindReplaceRequest request);
}
