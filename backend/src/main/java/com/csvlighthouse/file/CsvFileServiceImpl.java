package com.csvlighthouse.file;

import com.csvlighthouse.common.exceptions.BadRequestException;
import com.csvlighthouse.common.exceptions.NotFoundException;
import com.csvlighthouse.csv.CsvParser;
import com.csvlighthouse.csv.ParsedCsv;
import com.csvlighthouse.file.dto.CsvFileDto;
import com.csvlighthouse.file.dto.UpdateFileRequest;
import com.csvlighthouse.file.entity.CsvFile;
import com.csvlighthouse.file.repository.CsvFileRepository;
import com.csvlighthouse.lead.entity.LeadRow;
import com.csvlighthouse.lead.entity.LeadStatus;
import com.csvlighthouse.lead.repository.LeadRowRepository;
import com.csvlighthouse.workspace.MembershipGuard;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class CsvFileServiceImpl implements CsvFileService {

    private final CsvFileRepository fileRepo;
    private final LeadRowRepository rowRepo;
    private final CsvParser parser;
    private final MembershipGuard guard;

    public CsvFileServiceImpl(CsvFileRepository fileRepo, LeadRowRepository rowRepo,
                              CsvParser parser, MembershipGuard guard) {
        this.fileRepo = fileRepo;
        this.rowRepo = rowRepo;
        this.parser = parser;
        this.guard = guard;
    }

    @Override
    public List<CsvFileDto> list(Long workspaceId, Long userId) {
        guard.requireMember(workspaceId, userId);
        return fileRepo.findAllByWorkspaceIdOrderByCreatedAtDesc(workspaceId).stream()
                .map(f -> new CsvFileDto(f.getId(), f.getWorkspaceId(), f.getFileName(), f.getColumns(), 0, f.getCreatedAt()))
                .toList();
    }

    @Override
    @Transactional
    public CsvFileDto upload(Long workspaceId, Long userId, MultipartFile file) {
        guard.requireMember(workspaceId, userId);
        if (file.isEmpty()) throw new BadRequestException("Empty file");
        ParsedCsv parsed;
        try {
            parsed = parser.parse(file.getInputStream());
        } catch (IOException e) {
            throw new BadRequestException("Could not read CSV: " + e.getMessage());
        }
        CsvFile entity = new CsvFile();
        entity.setWorkspaceId(workspaceId);
        entity.setFileName(file.getOriginalFilename() == null ? "leads.csv" : file.getOriginalFilename());
        entity.setColumns(parsed.columns());
        entity = fileRepo.save(entity);

        // initial naive loop save before batch inserter
        List<LeadRow> batch = new ArrayList<>();
        long pos = 1024L;
        for (Map<String, String> rowMap : parsed.rows()) {
            LeadRow r = new LeadRow();
            r.setFileId(entity.getId());
            r.setData(rowMap);
            r.setPosition(pos);
            r.setStatus(LeadStatus.NONE);
            batch.add(r);
            pos += 1024L;
        }
        rowRepo.saveAll(batch);
        return new CsvFileDto(entity.getId(), workspaceId, entity.getFileName(), entity.getColumns(), batch.size(), entity.getCreatedAt());
    }

    @Override
    public CsvFileDto get(Long fileId, Long userId) {
        CsvFile f = fileRepo.findById(fileId).orElseThrow(() -> new NotFoundException("File not found"));
        guard.requireMember(f.getWorkspaceId(), userId);
        return new CsvFileDto(f.getId(), f.getWorkspaceId(), f.getFileName(), f.getColumns(), 0, f.getCreatedAt());
    }

    @Override
    @Transactional
    public CsvFileDto update(Long fileId, Long userId, UpdateFileRequest request) {
        CsvFile f = fileRepo.findById(fileId).orElseThrow(() -> new NotFoundException("File not found"));
        guard.requireMember(f.getWorkspaceId(), userId);
        if (request.fileName() != null) f.setFileName(request.fileName());
        fileRepo.save(f);
        return get(fileId, userId);
    }

    @Override
    @Transactional
    public void delete(Long fileId, Long userId) {
        CsvFile f = fileRepo.findById(fileId).orElseThrow(() -> new NotFoundException("File not found"));
        guard.requireMember(f.getWorkspaceId(), userId);
        fileRepo.delete(f);
    }

    @Override
    public CsvFileDto addColumn(Long fileId, Long userId, String name, String afterColumn) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    @Override
    public CsvFileDto deleteColumn(Long fileId, Long userId, String name) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    @Override
    public int getProgress(Long fileId, Long userId) {
        return 0;
    }

    @Override
    public void saveProgress(Long fileId, Long userId, int lastRowIndex) {
    }
}
