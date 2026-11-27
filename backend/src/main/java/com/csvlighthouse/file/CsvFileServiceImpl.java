package com.csvlighthouse.file;

import com.csvlighthouse.activity.ActivityEvent;
import com.csvlighthouse.auth.entity.AppUser;
import com.csvlighthouse.auth.repository.AppUserRepository;
import com.csvlighthouse.common.AppMetrics;
import com.csvlighthouse.common.exceptions.BadRequestException;
import com.csvlighthouse.common.exceptions.ConflictException;
import com.csvlighthouse.common.exceptions.ForbiddenException;
import com.csvlighthouse.common.exceptions.NotFoundException;
import com.csvlighthouse.common.exceptions.PayloadTooLargeException;
import com.csvlighthouse.csv.CsvParser;
import com.csvlighthouse.csv.ParsedCsv;
import com.csvlighthouse.file.dto.CsvFileDto;
import com.csvlighthouse.file.dto.UpdateFileRequest;
import com.csvlighthouse.file.entity.CsvFile;
import com.csvlighthouse.file.entity.UserFileProgress;
import com.csvlighthouse.file.entity.UserFileProgressId;
import com.csvlighthouse.file.repository.CsvFileRepository;
import com.csvlighthouse.file.repository.UserFileProgressRepository;
import com.csvlighthouse.lead.LeadRowBatchInserter;
import com.csvlighthouse.lead.entity.LeadRow;
import com.csvlighthouse.lead.repository.LeadRowRepository;
import com.csvlighthouse.workspace.MembershipGuard;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class CsvFileServiceImpl implements CsvFileService {

    static final long MAX_BYTES = 10L * 1024 * 1024;

    private final CsvFileRepository files;
    private final LeadRowRepository rows;
    private final UserFileProgressRepository progress;
    private final AppUserRepository users;
    private final CsvParser parser;
    private final LeadRowBatchInserter inserter;
    private final MembershipGuard guard;
    private final ApplicationEventPublisher events;
    private final AppMetrics metrics;
    private final int maxRows;

    public CsvFileServiceImpl(CsvFileRepository files, LeadRowRepository rows, UserFileProgressRepository progress,
                              AppUserRepository users, CsvParser parser, LeadRowBatchInserter inserter,
                              MembershipGuard guard, ApplicationEventPublisher events, AppMetrics metrics,
                              @Value("${app.csv.max-rows:50000}") int maxRows) {
        this.files = files;
        this.rows = rows;
        this.progress = progress;
        this.users = users;
        this.parser = parser;
        this.inserter = inserter;
        this.guard = guard;
        this.events = events;
        this.metrics = metrics;
        this.maxRows = maxRows;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CsvFileDto> list(Long workspaceId, Long userId) {
        guard.requireMember(workspaceId, userId);
        return files.findByWorkspaceIdOrderByUploadedAtDesc(workspaceId).stream().map(this::toDto).toList();
    }

    @Override
    @Transactional
    public CsvFileDto upload(Long workspaceId, Long userId, MultipartFile upload) {
        guard.requireMember(workspaceId, userId);
        String name = upload.getOriginalFilename();
        if (upload.isEmpty() || name == null || !name.toLowerCase().endsWith(".csv")) {
            throw new BadRequestException("Please upload a non-empty .csv file");
        }
        if (upload.getSize() > MAX_BYTES) {
            throw new PayloadTooLargeException("File is larger than 10 MB");
        }
        ParsedCsv parsed = metrics.timeParse(() -> {
            try (InputStream in = upload.getInputStream()) {
                return parser.parse(in);
            } catch (IOException e) {
                throw new BadRequestException("Could not read the file");
            }
        });
        if (parsed.rows().size() > maxRows) {
            throw new BadRequestException("File has more than " + maxRows + " rows");
        }
        String safeName = name.length() > 200 ? name.substring(name.length() - 200) : name;
        CsvFile file = new CsvFile(workspaceId, safeName, parsed.columns(), userId);
        file.setRowCount(parsed.rows().size());
        CsvFile saved = files.save(file);
        inserter.insertAll(saved.getId(), parsed.rows(), userId);
        metrics.fileUploaded(parsed.rows().size());
        publish(saved, userId, "FILE_UPLOADED", saved.getFileName() + " (" + parsed.rows().size() + " rows)");
        return toDto(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public CsvFileDto get(Long fileId, Long userId) {
        return toDto(guard.requireFileAccess(fileId, userId));
    }

    @Override
    @Transactional
    public CsvFileDto update(Long fileId, Long userId, UpdateFileRequest request) {
        CsvFile file = guard.requireFileAccess(fileId, userId);
        if (request.fileName() != null) {
            if (request.fileName().isBlank()) {
                throw new BadRequestException("fileName must not be blank");
            }
            file.setFileName(request.fileName().trim());
        }
        if (request.settings() != null) {
            Map<String, Object> merged = new LinkedHashMap<>(file.getSettings());
            merged.putAll(request.settings());
            file.setSettings(merged);
        }
        file.touch();
        return toDto(files.save(file));
    }

    @Override
    @Transactional
    public void delete(Long fileId, Long userId) {
        CsvFile file = guard.requireFileAccess(fileId, userId);
        boolean allowed = file.getUploadedBy().equals(userId) || guard.isOwner(file.getWorkspaceId(), userId);
        if (!allowed) {
            throw new ForbiddenException("Only the workspace owner or the uploader can delete a file");
        }
        files.delete(file);
        publish(file, userId, "FILE_DELETED", file.getFileName());
    }

    @Override
    @Transactional
    public CsvFileDto addColumn(Long fileId, Long userId, String name, String afterColumn) {
        CsvFile file = guard.requireFileAccess(fileId, userId);
        String column = name.trim();
        boolean exists = file.getColumns().stream().anyMatch(c -> c.equalsIgnoreCase(column));
        if (column.isEmpty() || exists) {
            throw new ConflictException("A column with this name already exists");
        }
        List<String> columns = new ArrayList<>(file.getColumns());
        int index = afterColumn == null ? -1 : columns.indexOf(afterColumn);
        columns.add(index < 0 ? columns.size() : index + 1, column);
        file.setColumns(columns);
        file.touch();
        return toDto(files.save(file));
    }

    @Override
    @Transactional
    public CsvFileDto deleteColumn(Long fileId, Long userId, String name) {
        CsvFile file = guard.requireFileAccess(fileId, userId);
        if (!file.getColumns().contains(name)) {
            throw new NotFoundException("Column not found");
        }
        if (file.getColumns().size() == 1) {
            throw new BadRequestException("A file needs at least one column");
        }
        List<String> columns = new ArrayList<>(file.getColumns());
        columns.remove(name);
        file.setColumns(columns);
        file.touch();
        // remove the value from every row; touching the rows makes other members' pollers refresh them
        List<LeadRow> all = rows.findByFileIdAndDeletedFalseOrderByPositionAsc(fileId);
        for (LeadRow row : all) {
            Map<String, String> data = new LinkedHashMap<>(row.getData());
            data.remove(name);
            row.setData(data);
            row.touch(userId);
        }
        rows.saveAll(all);
        publish(file, userId, "COLUMN_DELETED", "Deleted column \"" + name + "\" from " + file.getFileName());
        return toDto(files.save(file));
    }

    @Override
    @Transactional(readOnly = true)
    public int getProgress(Long fileId, Long userId) {
        guard.requireFileAccess(fileId, userId);
        return progress.findById(new UserFileProgressId(userId, fileId)).map(UserFileProgress::getLastRowIndex).orElse(0);
    }

    @Override
    @Transactional
    public void saveProgress(Long fileId, Long userId, int lastRowIndex) {
        guard.requireFileAccess(fileId, userId);
        UserFileProgress p = progress.findById(new UserFileProgressId(userId, fileId))
                .orElseGet(() -> new UserFileProgress(userId, fileId, 0));
        p.setLastRowIndex(lastRowIndex);
        progress.save(p);
    }

    private void publish(CsvFile file, Long userId, String action, String details) {
        events.publishEvent(ActivityEvent.builder().workspaceId(file.getWorkspaceId()).fileId(file.getId())
                .userId(userId).action(action).details(details).build());
    }

    private CsvFileDto toDto(CsvFile f) {
        String uploader = users.findById(f.getUploadedBy()).map(AppUser::getName).orElse("Unknown");
        return new CsvFileDto(f.getId(), f.getWorkspaceId(), f.getFileName(), f.getColumns(), f.getSettings(),
                f.getRowCount(), f.getUploadedBy(), uploader, f.getUploadedAt(), f.getUpdatedAt());
    }
}
