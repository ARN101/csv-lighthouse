package com.csvlighthouse.lead;

import com.csvlighthouse.activity.ActivityEvent;
import com.csvlighthouse.common.AppMetrics;
import com.csvlighthouse.common.exceptions.BadRequestException;
import com.csvlighthouse.common.exceptions.ConflictException;
import com.csvlighthouse.common.exceptions.NotFoundException;
import com.csvlighthouse.file.entity.CsvFile;
import com.csvlighthouse.file.repository.CsvFileRepository;
import com.csvlighthouse.lead.dto.BulkRequest;
import com.csvlighthouse.lead.dto.BulkResultDto;
import com.csvlighthouse.lead.dto.ChangesDto;
import com.csvlighthouse.lead.dto.CreateRowRequest;
import com.csvlighthouse.lead.dto.RowDto;
import com.csvlighthouse.lead.dto.UpdateRowRequest;
import com.csvlighthouse.lead.entity.LeadRow;
import com.csvlighthouse.lead.entity.LeadStatus;
import com.csvlighthouse.lead.repository.LeadRowRepository;
import com.csvlighthouse.workspace.MembershipGuard;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LeadRowServiceImpl implements LeadRowService {

    private static final int GAP = JdbcLeadRowBatchInserter.POSITION_GAP;

    private final LeadRowRepository rows;
    private final CsvFileRepository files;
    private final MembershipGuard guard;
    private final RowMapper mapper;
    private final ApplicationEventPublisher events;
    private final AppMetrics metrics;

    public LeadRowServiceImpl(LeadRowRepository rows, CsvFileRepository files, MembershipGuard guard,
                              RowMapper mapper, ApplicationEventPublisher events, AppMetrics metrics) {
        this.rows = rows;
        this.files = files;
        this.guard = guard;
        this.mapper = mapper;
        this.events = events;
        this.metrics = metrics;
    }

    @Override
    @Transactional(readOnly = true)
    public List<RowDto> list(Long fileId, Long userId) {
        guard.requireFileAccess(fileId, userId);
        return mapper.toDtos(rows.findByFileIdAndDeletedFalseOrderByPositionAsc(fileId));
    }

    @Override
    @Transactional(readOnly = true)
    public ChangesDto changes(Long fileId, Long userId, Instant since) {
        CsvFile file = guard.requireFileAccess(fileId, userId);
        Instant serverTime = Instant.now();
        List<LeadRow> changed = rows.findByFileIdAndUpdatedAtAfterOrderByPositionAsc(fileId, since);
        List<LeadRow> alive = changed.stream().filter(r -> !r.isDeleted()).toList();
        List<Long> deleted = changed.stream().filter(LeadRow::isDeleted).map(LeadRow::getId).toList();
        return new ChangesDto(serverTime, file.getColumns(), file.getSettings(), mapper.toDtos(alive), deleted);
    }

    @Override
    @Transactional
    public RowDto create(Long fileId, Long userId, CreateRowRequest request) {
        CsvFile file = guard.requireFileAccess(fileId, userId);
        Map<String, String> data = normalize(file.getColumns(), request.data());
        int position = nextPosition(fileId, request.afterRowId());
        LeadRow row = new LeadRow(fileId, position, data, userId);
        LeadRow saved = rows.save(row);
        file.setRowCount(file.getRowCount() + 1);
        file.touch();
        files.save(file);
        return mapper.toDto(saved);
    }

    @Override
    @Transactional(noRollbackFor = ConflictException.class)
    public RowDto update(Long rowId, Long userId, UpdateRowRequest request) {
        LeadRow row = rows.findById(rowId).filter(r -> !r.isDeleted())
                .orElseThrow(() -> new NotFoundException("Row not found"));
        CsvFile file = guard.requireFileAccess(row.getFileId(), userId);
        if (request.version() != row.getVersion()) {
            metrics.rowConflict();
            throw new ConflictException("Row was changed by someone else", mapper.toDto(row));
        }
        LeadStatus oldStatus = row.getStatus();
        if (request.data() != null) {
            Map<String, String> merged = new LinkedHashMap<>(row.getData());
            request.data().forEach((k, v) -> {
                if (file.getColumns().contains(k)) {
                    merged.put(k, v == null ? "" : v);
                }
            });
            row.setData(merged);
        }
        if (request.status() != null) {
            row.setStatus(parseStatus(request.status()));
        }
        if (request.visited() != null) {
            row.setVisited(request.visited());
        }
        row.touch(userId);
        LeadRow saved = rows.saveAndFlush(row);
        if (request.status() != null && saved.getStatus() != oldStatus) {
            String label = saved.getStatus() == null ? "NONE" : saved.getStatus().name();
            metrics.statusChanged(label, 1);
            publish(file, userId, "ROW_STATUS_CHANGED", "Set a lead to " + label);
        }
        return mapper.toDto(saved);
    }

    @Override
    @Transactional
    public BulkResultDto bulk(Long fileId, Long userId, BulkRequest request) {
        CsvFile file = guard.requireFileAccess(fileId, userId);
        List<LeadRow> targets = rows.findByIdInAndFileIdAndDeletedFalse(request.rowIds(), fileId);
        switch (request.action()) {
            case MARK_VISITED -> targets.forEach(r -> { r.setVisited(true); r.touch(userId); });
            case SET_STATUS -> {
                if (request.status() == null) {
                    throw new BadRequestException("status is required for SET_STATUS");
                }
                LeadStatus status = parseStatus(request.status());
                targets.forEach(r -> { r.setStatus(status); r.touch(userId); });
                String label = status == null ? "NONE" : status.name();
                metrics.statusChanged(label, targets.size());
                publish(file, userId, "ROW_STATUS_CHANGED", targets.size() + " leads set to " + label);
            }
            case DELETE -> {
                targets.forEach(r -> { r.setDeleted(true); r.touch(userId); });
                file.setRowCount(Math.max(0, file.getRowCount() - targets.size()));
                file.touch();
                files.save(file);
                publish(file, userId, "ROWS_DELETED", targets.size() + " rows deleted");
            }
            default -> throw new BadRequestException("Unknown action");
        }
        rows.saveAll(targets);
        return new BulkResultDto(targets.size());
    }

    private LeadStatus parseStatus(String value) {
        if ("NONE".equalsIgnoreCase(value) || value.isBlank()) {
            return null;
        }
        try {
            return LeadStatus.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Status must be HOT, FOLLOW_UP, DISQUALIFIED or NONE");
        }
    }

    /** Keeps only known columns and fills missing ones with an empty string. */
    private Map<String, String> normalize(List<String> columns, Map<String, String> input) {
        Map<String, String> data = new LinkedHashMap<>();
        for (String c : columns) {
            String v = input == null ? null : input.get(c);
            data.put(c, v == null ? "" : v);
        }
        return data;
    }

    /** Rows use gapped positions (1024, 2048 ...) so a new row can slot in between without renumbering. */
    private int nextPosition(Long fileId, Long afterRowId) {
        if (afterRowId == null) {
            return rows.maxPosition(fileId) + GAP;
        }
        LeadRow after = rows.findById(afterRowId).filter(r -> r.getFileId().equals(fileId))
                .orElseThrow(() -> new NotFoundException("Row to insert after was not found"));
        int next = rows.nextPositionAfter(fileId, after.getPosition());
        if (next == 0) {
            return after.getPosition() + GAP;
        }
        if (next - after.getPosition() < 2) {
            renumber(fileId);
            return nextPosition(fileId, afterRowId);
        }
        return after.getPosition() + (next - after.getPosition()) / 2;
    }

    private void renumber(Long fileId) {
        List<LeadRow> all = new ArrayList<>(rows.findByFileIdAndDeletedFalseOrderByPositionAsc(fileId));
        int pos = GAP;
        for (LeadRow r : all) {
            r.setPosition(pos);
            pos += GAP;
        }
        rows.saveAllAndFlush(all);
    }

    private void publish(CsvFile file, Long userId, String action, String details) {
        events.publishEvent(ActivityEvent.builder().workspaceId(file.getWorkspaceId()).fileId(file.getId())
                .userId(userId).action(action).details(file.getFileName() + ": " + details).build());
    }
}
