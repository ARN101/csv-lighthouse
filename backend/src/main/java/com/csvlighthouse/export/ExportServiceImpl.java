package com.csvlighthouse.export;

import com.csvlighthouse.common.exceptions.NotFoundException;
import com.csvlighthouse.file.entity.CsvFile;
import com.csvlighthouse.file.repository.CsvFileRepository;
import com.csvlighthouse.lead.entity.LeadRow;
import com.csvlighthouse.lead.repository.LeadRowRepository;
import com.csvlighthouse.workspace.MembershipGuard;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class ExportServiceImpl implements ExportService {

    private final CsvFileRepository fileRepo;
    private final LeadRowRepository rowRepo;
    private final MembershipGuard guard;

    public ExportServiceImpl(CsvFileRepository fileRepo, LeadRowRepository rowRepo, MembershipGuard guard) {
        this.fileRepo = fileRepo;
        this.rowRepo = rowRepo;
        this.guard = guard;
    }

    @Override
    public ExportResult export(Long fileId, Long userId, ExportMode mode, Set<Long> selectedIds, String search) {
        CsvFile f = fileRepo.findById(fileId).orElseThrow(() -> new NotFoundException("File not found"));
        guard.requireMember(f.getWorkspaceId(), userId);
        List<LeadRow> rows = rowRepo.findAllByFileIdAndDeletedFalseOrderByPositionAscIdAsc(fileId);
        StringBuilder sb = new StringBuilder();
        sb.append(String.join(",", f.getColumns())).append("\n");
        for (LeadRow r : rows) {
            if (mode == ExportMode.UNVISITED && r.isVisited()) continue;
            if (mode == ExportMode.SELECTED && !selectedIds.contains(r.getId())) continue;
            String line = f.getColumns().stream()
                    .map(c -> "\"" + r.getData().getOrDefault(c, "").replace("\"", "\"\"") + "\"")
                    .collect(Collectors.joining(","));
            sb.append(line).append("\n");
        }
        return new ExportResult(f.getFileName(), sb.toString().getBytes(StandardCharsets.UTF_8));
    }
}
