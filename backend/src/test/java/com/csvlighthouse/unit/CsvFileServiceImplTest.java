package com.csvlighthouse.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import com.csvlighthouse.file.CsvFileServiceImpl;
import com.csvlighthouse.file.dto.CsvFileDto;
import com.csvlighthouse.file.entity.CsvFile;
import com.csvlighthouse.file.repository.CsvFileRepository;
import com.csvlighthouse.file.repository.UserFileProgressRepository;
import com.csvlighthouse.lead.LeadRowBatchInserter;
import com.csvlighthouse.lead.entity.LeadRow;
import com.csvlighthouse.lead.repository.LeadRowRepository;
import com.csvlighthouse.workspace.MembershipGuard;
import com.csvlighthouse.workspace.entity.WorkspaceMemberId;
import com.csvlighthouse.workspace.repository.WorkspaceMemberRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

@ExtendWith(MockitoExtension.class)
class CsvFileServiceImplTest {

    @Mock private CsvFileRepository files;
    @Mock private LeadRowRepository rows;
    @Mock private UserFileProgressRepository progress;
    @Mock private AppUserRepository users;
    @Mock private CsvParser parser;
    @Mock private LeadRowBatchInserter inserter;
    @Mock private WorkspaceMemberRepository members;
    @Mock private ApplicationEventPublisher events;

    private MembershipGuard guard;
    private AppMetrics metrics;
    private CsvFileServiceImpl service;

    @BeforeEach
    void setUp() {
        guard = new MembershipGuard(members, files);
        metrics = new AppMetrics(new SimpleMeterRegistry());
        service = new CsvFileServiceImpl(files, rows, progress, users, parser, inserter, guard, events, metrics, 2);
    }

    @Test
    void upload_rejectsEmptyOrNonCsvFiles() {
        when(members.existsById(new WorkspaceMemberId(1L, 10L))).thenReturn(true);
        MockMultipartFile emptyFile = new MockMultipartFile("file", "leads.csv", "text/csv", new byte[0]);
        MockMultipartFile txtFile = new MockMultipartFile("file", "leads.txt", "text/plain", "a,b\n1,2\n".getBytes());

        assertThatThrownBy(() -> service.upload(1L, 10L, emptyFile))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.upload(1L, 10L, txtFile))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void upload_rejectsFilesLargerThan10Mb() {
        when(members.existsById(new WorkspaceMemberId(1L, 10L))).thenReturn(true);
        MultipartFile oversized = mock(MultipartFile.class);
        when(oversized.getOriginalFilename()).thenReturn("big.csv");
        when(oversized.isEmpty()).thenReturn(false);
        when(oversized.getSize()).thenReturn(10L * 1024 * 1024 + 1);

        assertThatThrownBy(() -> service.upload(1L, 10L, oversized))
                .isInstanceOf(PayloadTooLargeException.class)
                .hasMessageContaining("10 MB");
    }

    @Test
    void upload_rejectsFilesExceedingMaxRows() {
        when(members.existsById(new WorkspaceMemberId(1L, 10L))).thenReturn(true);
        MockMultipartFile file = new MockMultipartFile(
                "file", "leads.csv", "text/csv", "a\n1\n2\n3\n".getBytes(StandardCharsets.UTF_8));
        when(parser.parse(any())).thenReturn(new ParsedCsv(
                List.of("a"),
                List.of(Map.of("a", "1"), Map.of("a", "2"), Map.of("a", "3"))
        ));

        assertThatThrownBy(() -> service.upload(1L, 10L, file))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("more than 2 rows");
    }

    @Test
    void upload_savesFileInsertsRowsAndPublishesActivity() {
        when(members.existsById(new WorkspaceMemberId(1L, 10L))).thenReturn(true);
        MockMultipartFile file = new MockMultipartFile(
                "file", "leads.csv", "text/csv", "Company\nAcme\n".getBytes(StandardCharsets.UTF_8));
        ParsedCsv parsed = new ParsedCsv(List.of("Company"), List.of(Map.of("Company", "Acme")));
        when(parser.parse(any())).thenReturn(parsed);
        when(files.save(any(CsvFile.class))).thenAnswer(inv -> {
            CsvFile saved = inv.getArgument(0);
            saved.setId(99L);
            return saved;
        });
        AppUser uploader = new AppUser("Nihad", "nihad@example.com", "hash");
        when(users.findById(10L)).thenReturn(Optional.of(uploader));

        CsvFileDto dto = service.upload(1L, 10L, file);

        assertThat(dto.id()).isEqualTo(99L);
        assertThat(dto.rowCount()).isEqualTo(1);
        assertThat(dto.uploadedByName()).isEqualTo("Nihad");
        verify(inserter).insertAll(99L, parsed.rows(), 10L);
        ArgumentCaptor<ActivityEvent> eventCaptor = ArgumentCaptor.forClass(ActivityEvent.class);
        verify(events).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().getAction()).isEqualTo("FILE_UPLOADED");
    }

    @Test
    void addColumn_insertsAfterSpecifiedColumnOrAppendsAtEnd() {
        CsvFile file = new CsvFile(1L, "leads.csv", List.of("Company", "Email"), 10L);
        file.setId(5L);
        when(files.findById(5L)).thenReturn(Optional.of(file));
        when(members.existsById(new WorkspaceMemberId(1L, 10L))).thenReturn(true);
        when(files.save(any(CsvFile.class))).thenAnswer(inv -> inv.getArgument(0));
        when(users.findById(10L)).thenReturn(Optional.empty());

        CsvFileDto inserted = service.addColumn(5L, 10L, "Website", "Company");
        assertThat(inserted.columns()).containsExactly("Company", "Website", "Email");

        CsvFileDto appended = service.addColumn(5L, 10L, "Notes", null);
        assertThat(appended.columns()).containsExactly("Company", "Website", "Email", "Notes");
    }

    @Test
    void addColumn_rejectsDuplicateOrBlankColumnName() {
        CsvFile file = new CsvFile(1L, "leads.csv", List.of("Company", "Email"), 10L);
        file.setId(5L);
        when(files.findById(5L)).thenReturn(Optional.of(file));
        when(members.existsById(new WorkspaceMemberId(1L, 10L))).thenReturn(true);

        assertThatThrownBy(() -> service.addColumn(5L, 10L, "company", null))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.addColumn(5L, 10L, "   ", null))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void deleteColumn_removesColumnAndClearsCellFromAllRows() {
        CsvFile file = new CsvFile(1L, "leads.csv", List.of("Company", "Email"), 10L);
        file.setId(5L);
        LeadRow row = new LeadRow(5L, 1024, Map.of("Company", "Acme", "Email", "a@b.com"), 10L);
        when(files.findById(5L)).thenReturn(Optional.of(file));
        when(members.existsById(new WorkspaceMemberId(1L, 10L))).thenReturn(true);
        when(rows.findByFileIdAndDeletedFalseOrderByPositionAsc(5L)).thenReturn(List.of(row));
        when(files.save(any(CsvFile.class))).thenAnswer(inv -> inv.getArgument(0));
        when(users.findById(10L)).thenReturn(Optional.empty());

        CsvFileDto dto = service.deleteColumn(5L, 10L, "Email");

        assertThat(dto.columns()).containsExactly("Company");
        assertThat(row.getData()).containsOnlyKeys("Company");
        verify(rows).saveAll(List.of(row));
        verify(events).publishEvent(any(ActivityEvent.class));
    }

    @Test
    void deleteColumn_rejectsMissingColumnAndLastRemainingColumn() {
        CsvFile twoCols = new CsvFile(1L, "leads.csv", List.of("Company", "Email"), 10L);
        twoCols.setId(5L);
        when(files.findById(5L)).thenReturn(Optional.of(twoCols));
        when(members.existsById(new WorkspaceMemberId(1L, 10L))).thenReturn(true);

        assertThatThrownBy(() -> service.deleteColumn(5L, 10L, "Phone"))
                .isInstanceOf(NotFoundException.class);

        CsvFile oneCol = new CsvFile(1L, "leads.csv", List.of("Company"), 10L);
        oneCol.setId(6L);
        when(files.findById(6L)).thenReturn(Optional.of(oneCol));

        assertThatThrownBy(() -> service.deleteColumn(6L, 10L, "Company"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void deleteFile_rejectsNonOwnerNonUploader() {
        CsvFile file = new CsvFile(1L, "leads.csv", List.of("Company"), 10L);
        file.setId(5L);
        when(files.findById(5L)).thenReturn(Optional.of(file));
        when(members.existsById(new WorkspaceMemberId(1L, 20L))).thenReturn(true);
        when(members.findById(new WorkspaceMemberId(1L, 20L))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(5L, 20L))
                .isInstanceOf(ForbiddenException.class);
    }
}
