package com.csvlighthouse.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.csvlighthouse.activity.ActivityEvent;
import com.csvlighthouse.auth.repository.AppUserRepository;
import com.csvlighthouse.common.AppMetrics;
import com.csvlighthouse.common.exceptions.BadRequestException;
import com.csvlighthouse.common.exceptions.ConflictException;
import com.csvlighthouse.file.entity.CsvFile;
import com.csvlighthouse.file.repository.CsvFileRepository;
import com.csvlighthouse.lead.LeadRowServiceImpl;
import com.csvlighthouse.lead.RowMapper;
import com.csvlighthouse.lead.dto.BulkAction;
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
import com.csvlighthouse.workspace.entity.WorkspaceMemberId;
import com.csvlighthouse.workspace.repository.WorkspaceMemberRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class LeadRowServiceImplTest {

    @Mock private LeadRowRepository rows;
    @Mock private CsvFileRepository files;
    @Mock private WorkspaceMemberRepository members;
    @Mock private AppUserRepository users;
    @Mock private ApplicationEventPublisher events;

    private MembershipGuard guard;
    private SimpleMeterRegistry registry;
    private LeadRowServiceImpl service;

    @BeforeEach
    void setUp() {
        guard = new MembershipGuard(members, files);
        registry = new SimpleMeterRegistry();
        RowMapper mapper = new RowMapper(users);
        service = new LeadRowServiceImpl(rows, files, guard, mapper, events, new AppMetrics(registry));
    }

    private CsvFile sampleFile() {
        CsvFile file = new CsvFile(1L, "leads.csv", List.of("Company", "Email"), 10L);
        file.setId(5L);
        file.setRowCount(2);
        return file;
    }

    private LeadRow sampleRow(Long id, int position, int version) {
        LeadRow row = new LeadRow(5L, position, Map.of("Company", "Acme", "Email", "a@acme.test"), 10L);
        ReflectionTestUtils.setField(row, "id", id);
        ReflectionTestUtils.setField(row, "version", version);
        return row;
    }

    @Test
    void create_appendsWithGapWhenAfterRowIdIsNull() {
        CsvFile file = sampleFile();
        when(files.findById(5L)).thenReturn(Optional.of(file));
        when(members.existsById(new WorkspaceMemberId(1L, 10L))).thenReturn(true);
        when(rows.maxPosition(5L)).thenReturn(2048);
        when(rows.save(any(LeadRow.class))).thenAnswer(inv -> {
            LeadRow r = inv.getArgument(0);
            ReflectionTestUtils.setField(r, "id", 30L);
            return r;
        });

        RowDto created = service.create(5L, 10L, new CreateRowRequest(null, Map.of("Company", "Beta", "Unknown", "ignored")));

        assertThat(created.position()).isEqualTo(3072);
        assertThat(created.data()).containsExactly(Map.entry("Company", "Beta"), Map.entry("Email", ""));
        assertThat(file.getRowCount()).isEqualTo(3);
        verify(files).save(file);
    }

    @Test
    void create_insertsAtMidpointBetweenGappedPositions() {
        CsvFile file = sampleFile();
        LeadRow after = sampleRow(1L, 1024, 0);
        when(files.findById(5L)).thenReturn(Optional.of(file));
        when(members.existsById(new WorkspaceMemberId(1L, 10L))).thenReturn(true);
        when(rows.findById(1L)).thenReturn(Optional.of(after));
        when(rows.nextPositionAfter(5L, 1024)).thenReturn(2048);
        when(rows.save(any(LeadRow.class))).thenAnswer(inv -> inv.getArgument(0));

        RowDto created = service.create(5L, 10L, new CreateRowRequest(1L, Map.of("Company", "Mid")));

        assertThat(created.position()).isEqualTo(1536);
    }

    @Test
    void create_renumbersWhenGapExhaustedBeforeInserting() {
        CsvFile file = sampleFile();
        LeadRow first = sampleRow(1L, 1024, 0);
        LeadRow second = sampleRow(2L, 1025, 0);
        when(files.findById(5L)).thenReturn(Optional.of(file));
        when(members.existsById(new WorkspaceMemberId(1L, 10L))).thenReturn(true);
        when(rows.findById(1L)).thenReturn(Optional.of(first));
        when(rows.nextPositionAfter(5L, 1024)).thenReturn(1025, 2048);
        when(rows.findByFileIdAndDeletedFalseOrderByPositionAsc(5L)).thenReturn(List.of(first, second));
        when(rows.save(any(LeadRow.class))).thenAnswer(inv -> inv.getArgument(0));

        RowDto created = service.create(5L, 10L, new CreateRowRequest(1L, Map.of("Company", "Mid")));

        assertThat(first.getPosition()).isEqualTo(1024);
        assertThat(second.getPosition()).isEqualTo(2048);
        assertThat(created.position()).isEqualTo(1536);
        verify(rows).saveAllAndFlush(List.of(first, second));
    }

    @Test
    void changes_splitsUpdatedRowsAndDeletedIdsSinceTimestamp() {
        CsvFile file = sampleFile();
        Instant since = Instant.parse("2026-01-01T00:00:00Z");
        LeadRow alive = sampleRow(1L, 1024, 1);
        LeadRow deleted = sampleRow(2L, 2048, 2);
        deleted.setDeleted(true);

        when(files.findById(5L)).thenReturn(Optional.of(file));
        when(members.existsById(new WorkspaceMemberId(1L, 10L))).thenReturn(true);
        when(rows.findByFileIdAndUpdatedAtAfterOrderByPositionAsc(5L, since)).thenReturn(List.of(alive, deleted));

        ChangesDto result = service.changes(5L, 10L, since);

        assertThat(result.columns()).containsExactly("Company", "Email");
        assertThat(result.rows()).extracting(RowDto::id).containsExactly(1L);
        assertThat(result.deletedIds()).containsExactly(2L);
    }

    @Test
    void update_throwsConflictWithCurrentRowOnVersionMismatch() {
        CsvFile file = sampleFile();
        LeadRow current = sampleRow(1L, 1024, 3);
        when(rows.findById(1L)).thenReturn(Optional.of(current));
        when(files.findById(5L)).thenReturn(Optional.of(file));
        when(members.existsById(new WorkspaceMemberId(1L, 20L))).thenReturn(true);

        UpdateRowRequest staleRequest = new UpdateRowRequest(2, Map.of("Company", "Stale"), null, null);

        assertThatThrownBy(() -> service.update(1L, 20L, staleRequest))
                .isInstanceOf(ConflictException.class)
                .satisfies(ex -> {
                    ConflictException conflict = (ConflictException) ex;
                    assertThat(conflict.getCurrent()).isInstanceOf(RowDto.class);
                    RowDto dto = (RowDto) conflict.getCurrent();
                    assertThat(dto.version()).isEqualTo(3);
                });

        assertThat(registry.counter("csvlighthouse_row_conflicts_total").count()).isEqualTo(1.0);
    }

    @Test
    void update_mergesKnownColumnsUpdatesStatusAndPublishesEvent() {
        CsvFile file = sampleFile();
        LeadRow row = sampleRow(1L, 1024, 1);
        when(rows.findById(1L)).thenReturn(Optional.of(row));
        when(files.findById(5L)).thenReturn(Optional.of(file));
        when(members.existsById(new WorkspaceMemberId(1L, 10L))).thenReturn(true);
        when(rows.saveAndFlush(row)).thenReturn(row);

        RowDto updated = service.update(1L, 10L,
                new UpdateRowRequest(1, Map.of("Company", "Acme Corp", "Extra", "skip"), "HOT", true));

        assertThat(updated.data()).containsEntry("Company", "Acme Corp").doesNotContainKey("Extra");
        assertThat(updated.status()).isEqualTo("HOT");
        assertThat(updated.visited()).isTrue();
        verify(events).publishEvent(any(ActivityEvent.class));
    }

    @Test
    void bulk_deleteSoftDeletesRowsAndDecrementsRowCount() {
        CsvFile file = sampleFile();
        LeadRow r1 = sampleRow(1L, 1024, 0);
        LeadRow r2 = sampleRow(2L, 2048, 0);
        when(files.findById(5L)).thenReturn(Optional.of(file));
        when(members.existsById(new WorkspaceMemberId(1L, 10L))).thenReturn(true);
        when(rows.findByIdInAndFileIdAndDeletedFalse(List.of(1L, 2L), 5L)).thenReturn(List.of(r1, r2));

        BulkResultDto res = service.bulk(5L, 10L, new BulkRequest(List.of(1L, 2L), BulkAction.DELETE, null));

        assertThat(res.affected()).isEqualTo(2);
        assertThat(r1.isDeleted()).isTrue();
        assertThat(r2.isDeleted()).isTrue();
        assertThat(file.getRowCount()).isZero();
        verify(rows).saveAll(List.of(r1, r2));
        verify(events).publishEvent(any(ActivityEvent.class));
    }

    @Test
    void bulk_setStatusRequiresStatus() {
        CsvFile file = sampleFile();
        when(files.findById(5L)).thenReturn(Optional.of(file));
        when(members.existsById(new WorkspaceMemberId(1L, 10L))).thenReturn(true);
        when(rows.findByIdInAndFileIdAndDeletedFalse(List.of(1L), 5L)).thenReturn(List.of(sampleRow(1L, 1024, 0)));

        assertThatThrownBy(() -> service.bulk(5L, 10L, new BulkRequest(List.of(1L), BulkAction.SET_STATUS, null)))
                .isInstanceOf(BadRequestException.class);
    }
}
