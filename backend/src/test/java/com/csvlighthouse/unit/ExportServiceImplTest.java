package com.csvlighthouse.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.csvlighthouse.common.exceptions.BadRequestException;
import com.csvlighthouse.csv.CommonsCsvWriter;
import com.csvlighthouse.export.ExportMode;
import com.csvlighthouse.export.ExportResult;
import com.csvlighthouse.export.ExportServiceImpl;
import com.csvlighthouse.file.entity.CsvFile;
import com.csvlighthouse.file.repository.CsvFileRepository;
import com.csvlighthouse.lead.entity.LeadRow;
import com.csvlighthouse.lead.entity.LeadStatus;
import com.csvlighthouse.lead.repository.LeadRowRepository;
import com.csvlighthouse.workspace.MembershipGuard;
import com.csvlighthouse.workspace.entity.WorkspaceMemberId;
import com.csvlighthouse.workspace.repository.WorkspaceMemberRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ExportServiceImplTest {

    @Mock private LeadRowRepository rows;
    @Mock private CsvFileRepository files;
    @Mock private WorkspaceMemberRepository members;

    private ExportServiceImpl service;

    @BeforeEach
    void setUp() {
        MembershipGuard guard = new MembershipGuard(members, files);
        service = new ExportServiceImpl(rows, new CommonsCsvWriter(), guard);

        CsvFile file = new CsvFile(1L, "leads.csv", List.of("Company", "Note"), 10L);
        file.setId(5L);
        when(files.findById(5L)).thenReturn(Optional.of(file));
        when(members.existsById(new WorkspaceMemberId(1L, 10L))).thenReturn(true);
    }

    private LeadRow row(Long id, int pos, String company, String note, LeadStatus status, boolean visited) {
        LeadRow r = new LeadRow(5L, pos, Map.of("Company", company, "Note", note), 10L);
        ReflectionTestUtils.setField(r, "id", id);
        r.setStatus(status);
        r.setVisited(visited);
        return r;
    }

    @Test
    void exportAll_includesUtf8BomFormulaGuardAndMetadataColumns() {
        LeadRow r1 = row(1L, 1024, "Acme", "=SUM(A1)", LeadStatus.HOT, true);
        LeadRow r2 = row(2L, 2048, "+Evil", "-cmd", null, false);
        when(rows.findByFileIdAndDeletedFalseOrderByPositionAsc(5L)).thenReturn(List.of(r1, r2));

        ExportResult result = service.export(5L, 10L, ExportMode.ALL, null, null);
        String csv = new String(result.content(), StandardCharsets.UTF_8);

        assertThat(result.fileName()).isEqualTo("leads-all.csv");
        assertThat(csv).startsWith("\uFEFFCompany,Note,Lead Status,Visited");
        assertThat(csv).contains("Acme,'=SUM(A1),HOT,Yes");
        assertThat(csv).contains("'+Evil,'-cmd,,No");
    }

    @Test
    void exportUnvisited_filtersOutVisitedRows() {
        LeadRow visited = row(1L, 1024, "VisitedCo", "ok", LeadStatus.HOT, true);
        LeadRow unvisited = row(2L, 2048, "UnvisitedCo", "ok", null, false);
        when(rows.findByFileIdAndDeletedFalseOrderByPositionAsc(5L)).thenReturn(List.of(visited, unvisited));

        ExportResult result = service.export(5L, 10L, ExportMode.UNVISITED, null, null);
        String csv = new String(result.content(), StandardCharsets.UTF_8);

        assertThat(result.fileName()).isEqualTo("leads-unvisited.csv");
        assertThat(csv).contains("UnvisitedCo");
        assertThat(csv).doesNotContain("VisitedCo");
    }

    @Test
    void exportSelected_filtersByIdsAndRequiresNonEmptyIds() {
        LeadRow r1 = row(1L, 1024, "First", "ok", null, false);
        LeadRow r2 = row(2L, 2048, "Second", "ok", null, false);
        when(rows.findByFileIdAndDeletedFalseOrderByPositionAsc(5L)).thenReturn(List.of(r1, r2));

        ExportResult result = service.export(5L, 10L, ExportMode.SELECTED, Set.of(2L), null);
        String csv = new String(result.content(), StandardCharsets.UTF_8);

        assertThat(result.fileName()).isEqualTo("leads-selected.csv");
        assertThat(csv).contains("Second");
        assertThat(csv).doesNotContain("First");

        assertThatThrownBy(() -> service.export(5L, 10L, ExportMode.SELECTED, Set.of(), null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void exportFiltered_matchesSearchQueryCaseInsensitively() {
        LeadRow r1 = row(1L, 1024, "Acme", "Dhaka", null, false);
        LeadRow r2 = row(2L, 2048, "Beta", "London", null, false);
        when(rows.findByFileIdAndDeletedFalseOrderByPositionAsc(5L)).thenReturn(List.of(r1, r2));

        ExportResult result = service.export(5L, 10L, ExportMode.FILTERED, null, "  dhaka ");
        String csv = new String(result.content(), StandardCharsets.UTF_8);

        assertThat(result.fileName()).isEqualTo("leads-filtered.csv");
        assertThat(csv).contains("Acme,Dhaka");
        assertThat(csv).doesNotContain("Beta,London");
    }
}
