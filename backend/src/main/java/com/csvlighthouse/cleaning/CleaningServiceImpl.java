package com.csvlighthouse.cleaning;

import com.csvlighthouse.cleaning.dto.*;
import com.csvlighthouse.common.exceptions.NotFoundException;
import com.csvlighthouse.file.entity.CsvFile;
import com.csvlighthouse.file.repository.CsvFileRepository;
import com.csvlighthouse.lead.entity.LeadRow;
import com.csvlighthouse.lead.repository.LeadRowRepository;
import com.csvlighthouse.workspace.MembershipGuard;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CleaningServiceImpl implements CleaningService {

    private final CsvFileRepository fileRepo;
    private final LeadRowRepository rowRepo;
    private final MembershipGuard guard;

    public CleaningServiceImpl(CsvFileRepository fileRepo, LeadRowRepository rowRepo, MembershipGuard guard) {
        this.fileRepo = fileRepo;
        this.rowRepo = rowRepo;
        this.guard = guard;
    }

    @Override
    public DuplicateScanDto scanDuplicates(Long fileId, Long userId, DuplicateKey by) {
        CsvFile f = fileRepo.findById(fileId).orElseThrow(() -> new NotFoundException("File not found"));
        guard.requireMember(f.getWorkspaceId(), userId);
        List<LeadRow> rows = rowRepo.findAllByFileIdAndDeletedFalseOrderByPositionAscIdAsc(fileId);
        // inline switch before Strategy/Factory refactor
        Map<String, List<Long>> groups = new LinkedHashMap<>();
        for (LeadRow r : rows) {
            String key = null;
            if (by == DuplicateKey.EMAIL) {
                for (var e : r.getData().entrySet()) {
                    if (e.getKey().toLowerCase().contains("email") && e.getValue() != null && !e.getValue().isBlank()) {
                        key = e.getValue().trim().toLowerCase();
                        break;
                    }
                }
            } else if (by == DuplicateKey.COMPANY) {
                for (var e : r.getData().entrySet()) {
                    if (e.getKey().toLowerCase().contains("company") && e.getValue() != null && !e.getValue().isBlank()) {
                        key = e.getValue().trim().toLowerCase();
                        break;
                    }
                }
            } else {
                for (var e : r.getData().entrySet()) {
                    if (e.getKey().toLowerCase().contains("web") || e.getKey().toLowerCase().contains("url")) {
                        key = UrlUtils.extractDomain(e.getValue());
                        break;
                    }
                }
            }
            if (key != null && !key.isBlank()) {
                groups.computeIfAbsent(key, k -> new ArrayList<>()).add(r.getId());
            }
        }
        List<DuplicateGroupDto> dupes = groups.entrySet().stream()
                .filter(e -> e.getValue().size() > 1)
                .map(e -> new DuplicateGroupDto(e.getKey(), e.getValue().get(0), e.getValue().subList(1, e.getValue().size())))
                .toList();
        int extra = dupes.stream().mapToInt(d -> d.duplicateIds().size()).sum();
        return new DuplicateScanDto(dupes.size(), extra, dupes);
    }

    @Override
    @Transactional
    public CleanResultDto purgeDuplicates(Long fileId, Long userId, DuplicateKey by) {
        DuplicateScanDto scan = scanDuplicates(fileId, userId, by);
        int deleted = 0;
        for (DuplicateGroupDto g : scan.groups()) {
            for (Long id : g.duplicateIds()) {
                rowRepo.findById(id).ifPresent(r -> { r.setDeleted(true); rowRepo.save(r); });
                deleted++;
            }
        }
        return new CleanResultDto(deleted);
    }

    @Override
    @Transactional
    public CleanResultDto stripTracking(Long fileId, Long userId) {
        CsvFile f = fileRepo.findById(fileId).orElseThrow(() -> new NotFoundException("File not found"));
        guard.requireMember(f.getWorkspaceId(), userId);
        int changed = 0;
        for (LeadRow r : rowRepo.findAllByFileIdAndDeletedFalseOrderByPositionAscIdAsc(fileId)) {
            boolean dirty = false;
            Map<String, String> copy = new LinkedHashMap<>(r.getData());
            for (var e : copy.entrySet()) {
                if (e.getValue() != null && e.getValue().contains("utm_")) {
                    e.setValue(UrlUtils.stripTrackingParams(e.getValue()));
                    dirty = true;
                }
            }
            if (dirty) {
                r.setData(copy);
                rowRepo.save(r);
                changed++;
            }
        }
        return new CleanResultDto(changed);
    }

    @Override
    public CleanResultDto extractDomain(Long fileId, Long userId, ExtractDomainRequest request) {
        return new CleanResultDto(0);
    }

    @Override
    public CleanResultDto findReplace(Long fileId, Long userId, FindReplaceRequest request) {
        return new CleanResultDto(0);
    }
}
