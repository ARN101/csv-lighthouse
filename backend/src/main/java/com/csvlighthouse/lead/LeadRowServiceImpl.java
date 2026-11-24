package com.csvlighthouse.lead;

import com.csvlighthouse.common.exceptions.NotFoundException;
import com.csvlighthouse.file.entity.CsvFile;
import com.csvlighthouse.file.repository.CsvFileRepository;
import com.csvlighthouse.lead.dto.*;
import com.csvlighthouse.lead.entity.LeadRow;
import com.csvlighthouse.lead.entity.LeadStatus;
import com.csvlighthouse.lead.repository.LeadRowRepository;
import com.csvlighthouse.workspace.MembershipGuard;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LeadRowServiceImpl implements LeadRowService {

    private final LeadRowRepository rowRepo;
    private final CsvFileRepository fileRepo;
    private final MembershipGuard guard;
    private final RowMapper mapper;

    public LeadRowServiceImpl(LeadRowRepository rowRepo, CsvFileRepository fileRepo,
                              MembershipGuard guard, RowMapper mapper) {
        this.rowRepo = rowRepo;
        this.fileRepo = fileRepo;
        this.guard = guard;
        this.mapper = mapper;
    }

    @Override
    public List<RowDto> list(Long fileId, Long userId) {
        CsvFile f = fileRepo.findById(fileId).orElseThrow(() -> new NotFoundException("File not found"));
        guard.requireMember(f.getWorkspaceId(), userId);
        return rowRepo.findAllByFileIdAndDeletedFalseOrderByPositionAscIdAsc(fileId).stream()
                .map(mapper::toDto).toList();
    }

    @Override
    @Transactional
    public RowDto create(Long fileId, Long userId, CreateRowRequest request) {
        CsvFile f = fileRepo.findById(fileId).orElseThrow(() -> new NotFoundException("File not found"));
        guard.requireMember(f.getWorkspaceId(), userId);
        LeadRow row = new LeadRow();
        row.setFileId(fileId);
        row.setData(request.data() == null ? new HashMap<>() : new HashMap<>(request.data()));
        row.setStatus(LeadStatus.NONE);
        row.setPosition(1024L * (rowRepo.countByFileIdAndDeletedFalse(fileId) + 1));
        return mapper.toDto(rowRepo.save(row));
    }

    @Override
    @Transactional
    public RowDto update(Long rowId, Long userId, UpdateRowRequest request) {
        LeadRow row = rowRepo.findById(rowId).orElseThrow(() -> new NotFoundException("Row not found"));
        CsvFile f = fileRepo.findById(row.getFileId()).orElseThrow();
        guard.requireMember(f.getWorkspaceId(), userId);
        if (request.data() != null) {
            Map<String, String> merged = new HashMap<>(row.getData());
            merged.putAll(request.data());
            row.setData(merged);
        }
        if (request.status() != null) row.setStatus(request.status());
        if (request.visited() != null) row.setVisited(request.visited());
        return mapper.toDto(rowRepo.save(row));
    }

    @Override
    @Transactional
    public BulkResultDto bulk(Long fileId, Long userId, BulkRequest request) {
        CsvFile f = fileRepo.findById(fileId).orElseThrow(() -> new NotFoundException("File not found"));
        guard.requireMember(f.getWorkspaceId(), userId);
        int updated = 0;
        for (Long id : request.rowIds()) {
            LeadRow r = rowRepo.findById(id).orElse(null);
            if (r == null) continue;
            if (request.action() == BulkAction.DELETE) r.setDeleted(true);
            else if (request.action() == BulkAction.MARK_VISITED) r.setVisited(true);
            rowRepo.save(r);
            updated++;
        }
        return new BulkResultDto(updated);
    }

    @Override
    public ChangesDto changesSince(Long fileId, Long userId, Instant since) {
        return new ChangesDto(List.of(), List.of(), Instant.now());
    }
}
