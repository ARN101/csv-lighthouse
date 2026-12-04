package com.csvlighthouse.export;

import com.csvlighthouse.common.exceptions.BadRequestException;
import com.csvlighthouse.csv.CsvWriter;
import com.csvlighthouse.file.entity.CsvFile;
import com.csvlighthouse.lead.entity.LeadRow;
import com.csvlighthouse.lead.repository.LeadRowRepository;
import com.csvlighthouse.workspace.MembershipGuard;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExportServiceImpl implements ExportService {

    private final LeadRowRepository rows;
    private final CsvWriter writer;
    private final MembershipGuard guard;

    public ExportServiceImpl(LeadRowRepository rows, CsvWriter writer, MembershipGuard guard) {
        this.rows = rows;
        this.writer = writer;
        this.guard = guard;
    }

    @Override
    @Transactional(readOnly = true)
    public ExportResult export(Long fileId, Long userId, ExportMode mode, Set<Long> ids, String query) {
        CsvFile file = guard.requireFileAccess(fileId, userId);
        RowFilter filter = filterFor(mode, ids, query);

        List<String> header = new ArrayList<>(file.getColumns());
        header.add("Lead Status");
        header.add("Visited");

        List<List<String>> out = new ArrayList<>();
        for (LeadRow row : rows.findByFileIdAndDeletedFalseOrderByPositionAsc(fileId)) {
            if (!filter.accepts(row)) {
                continue;
            }
            List<String> cells = new ArrayList<>();
            for (String c : file.getColumns()) {
                cells.add(row.getData().getOrDefault(c, ""));
            }
            cells.add(row.getStatus() == null ? "" : row.getStatus().name());
            cells.add(row.isVisited() ? "Yes" : "No");
            out.add(cells);
        }
        String base = file.getFileName().replaceAll("(?i)\\.csv$", "");
        return new ExportResult(base + "-" + mode.name().toLowerCase() + ".csv", writer.write(header, out));
    }

    /** Picks the Strategy for the requested mode. */
    private RowFilter filterFor(ExportMode mode, Set<Long> ids, String query) {
        return switch (mode) {
            case ALL -> new AllRowsFilter();
            case UNVISITED -> new UnvisitedFilter();
            case SELECTED -> {
                if (ids == null || ids.isEmpty()) {
                    throw new BadRequestException("ids are required for SELECTED export");
                }
                yield new SelectedFilter(ids);
            }
            case FILTERED -> new SearchFilter(query);
        };
    }
}
