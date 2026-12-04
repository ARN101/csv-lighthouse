package com.csvlighthouse.cleaning;

import com.csvlighthouse.activity.ActivityEvent;
import com.csvlighthouse.cleaning.dto.CleanResultDto;
import com.csvlighthouse.cleaning.dto.DuplicateGroupDto;
import com.csvlighthouse.cleaning.dto.DuplicateScanDto;
import com.csvlighthouse.cleaning.dto.ExtractDomainRequest;
import com.csvlighthouse.cleaning.dto.FindReplaceRequest;
import com.csvlighthouse.common.AppMetrics;
import com.csvlighthouse.common.exceptions.BadRequestException;
import com.csvlighthouse.file.entity.CsvFile;
import com.csvlighthouse.file.repository.CsvFileRepository;
import com.csvlighthouse.lead.entity.LeadRow;
import com.csvlighthouse.lead.repository.LeadRowRepository;
import com.csvlighthouse.workspace.MembershipGuard;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CleaningServiceImpl implements CleaningService {

    private final LeadRowRepository rows;
    private final CsvFileRepository files;
    private final MembershipGuard guard;
    private final DuplicateStrategyFactory factory;
    private final ApplicationEventPublisher events;
    private final AppMetrics metrics;

    public CleaningServiceImpl(LeadRowRepository rows, CsvFileRepository files, MembershipGuard guard,
                               DuplicateStrategyFactory factory, ApplicationEventPublisher events, AppMetrics metrics) {
        this.rows = rows;
        this.files = files;
        this.guard = guard;
        this.factory = factory;
        this.events = events;
        this.metrics = metrics;
    }

    @Override
    @Transactional(readOnly = true)
    public DuplicateScanDto scanDuplicates(Long fileId, Long userId, DuplicateKey key) {
        CsvFile file = guard.requireFileAccess(fileId, userId);
        Map<String, List<LeadRow>> groups = groupByKey(file, key);
        List<DuplicateGroupDto> dtos = new ArrayList<>();
        int removable = 0;
        for (Map.Entry<String, List<LeadRow>> e : groups.entrySet()) {
            if (e.getValue().size() > 1) {
                dtos.add(new DuplicateGroupDto(e.getKey(), e.getValue().stream().map(LeadRow::getId).toList()));
                removable += e.getValue().size() - 1;
            }
        }
        return new DuplicateScanDto(dtos, removable);
    }

    @Override
    @Transactional
    public CleanResultDto purgeDuplicates(Long fileId, Long userId, DuplicateKey key) {
        CsvFile file = guard.requireFileAccess(fileId, userId);
        List<LeadRow> toDelete = new ArrayList<>();
        for (List<LeadRow> group : groupByKey(file, key).values()) {
            toDelete.addAll(group.subList(1, group.size()));   // keep the first occurrence
        }
        toDelete.forEach(r -> {
            r.setDeleted(true);
            r.touch(userId);
        });
        rows.saveAll(toDelete);
        file.setRowCount(Math.max(0, file.getRowCount() - toDelete.size()));
        file.touch();
        files.save(file);
        finish(file, userId, "DUPLICATES_PURGED", "duplicates", file.getFileName() + ": removed " + toDelete.size()
                + " duplicates by " + key.name().toLowerCase());
        return new CleanResultDto(toDelete.size());
    }

    @Override
    @Transactional
    public CleanResultDto stripTracking(Long fileId, Long userId) {
        CsvFile file = guard.requireFileAccess(fileId, userId);
        int changed = applyToAll(file, userId, new StripTrackingParamsTransformer());
        finish(file, userId, "TRACKING_STRIPPED", "strip_tracking", file.getFileName() + ": cleaned " + changed + " rows");
        return new CleanResultDto(changed);
    }

    @Override
    @Transactional
    public CleanResultDto extractDomain(Long fileId, Long userId, ExtractDomainRequest request) {
        CsvFile file = guard.requireFileAccess(fileId, userId);
        if (!file.getColumns().contains(request.sourceColumn())) {
            throw new BadRequestException("Source column not found");
        }
        String target = request.targetColumn() == null || request.targetColumn().isBlank()
                ? "Clean Domain" : request.targetColumn().trim();
        if (!file.getColumns().contains(target)) {
            List<String> columns = new ArrayList<>(file.getColumns());
            columns.add(target);
            file.setColumns(columns);
        }
        int changed = applyToAll(file, userId, new ExtractDomainTransformer(request.sourceColumn(), target));
        finish(file, userId, "DOMAIN_EXTRACTED", "extract_domain", file.getFileName() + ": filled \"" + target + "\" for " + changed + " rows");
        return new CleanResultDto(changed);
    }

    @Override
    @Transactional
    public CleanResultDto findReplace(Long fileId, Long userId, FindReplaceRequest request) {
        CsvFile file = guard.requireFileAccess(fileId, userId);
        if (request.column() != null && !file.getColumns().contains(request.column())) {
            throw new BadRequestException("Column not found");
        }
        int changed = applyToAll(file, userId, new FindReplaceTransformer(
                request.find(), request.replace(), request.column(), request.caseSensitive()));
        finish(file, userId, "FIND_REPLACE", "find_replace", file.getFileName() + ": replaced text in " + changed + " rows");
        return new CleanResultDto(changed);
    }

    /** Runs one transformer over every live row; changed rows are touched so other members' pollers pick them up. */
    private int applyToAll(CsvFile file, Long userId, RowTransformer transformer) {
        List<LeadRow> changedRows = new ArrayList<>();
        for (LeadRow row : rows.findByFileIdAndDeletedFalseOrderByPositionAsc(file.getId())) {
            Map<String, String> copy = new LinkedHashMap<>(row.getData());
            if (transformer.apply(copy, file.getColumns())) {
                row.setData(copy);
                row.touch(userId);
                changedRows.add(row);
            }
        }
        rows.saveAll(changedRows);
        return changedRows.size();
    }

    private Map<String, List<LeadRow>> groupByKey(CsvFile file, DuplicateKey key) {
        DuplicateKeyStrategy strategy = factory.of(key);
        Map<String, List<LeadRow>> groups = new LinkedHashMap<>();
        for (LeadRow row : rows.findByFileIdAndDeletedFalseOrderByPositionAsc(file.getId())) {
            String k = strategy.keyOf(row.getData(), file.getColumns());
            if (k != null) {
                groups.computeIfAbsent(k, x -> new ArrayList<>()).add(row);
            }
        }
        return groups;
    }

    private void finish(CsvFile file, Long userId, String action, String metric, String details) {
        file.touch();
        files.save(file);
        metrics.cleanup(metric);
        events.publishEvent(ActivityEvent.builder().workspaceId(file.getWorkspaceId()).fileId(file.getId())
                .userId(userId).action(action).details(details).build());
    }
}
