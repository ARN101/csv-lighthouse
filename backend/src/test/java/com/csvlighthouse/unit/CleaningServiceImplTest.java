package com.csvlighthouse.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.csvlighthouse.activity.ActivityEvent;
import com.csvlighthouse.cleaning.CleaningServiceImpl;
import com.csvlighthouse.cleaning.CompanyKeyStrategy;
import com.csvlighthouse.cleaning.DomainKeyStrategy;
import com.csvlighthouse.cleaning.DuplicateKey;
import com.csvlighthouse.cleaning.DuplicateStrategyFactory;
import com.csvlighthouse.cleaning.EmailKeyStrategy;
import com.csvlighthouse.cleaning.dto.CleanResultDto;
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
import com.csvlighthouse.workspace.entity.WorkspaceMemberId;
import com.csvlighthouse.workspace.repository.WorkspaceMemberRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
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
class CleaningServiceImplTest {

    @Mock private LeadRowRepository rows;
    @Mock private CsvFileRepository files;
    @Mock private WorkspaceMemberRepository members;
    @Mock private ApplicationEventPublisher events;

    private SimpleMeterRegistry registry;
    private CleaningServiceImpl service;

    @BeforeEach
    void setUp() {
        MembershipGuard guard = new MembershipGuard(members, files);
        DuplicateStrategyFactory factory = new DuplicateStrategyFactory(
                List.of(new DomainKeyStrategy(), new CompanyKeyStrategy(), new EmailKeyStrategy()));
        registry = new SimpleMeterRegistry();
        service = new CleaningServiceImpl(rows, files, guard, factory, events, new AppMetrics(registry));
    }

    private CsvFile sampleFile(List<String> columns, int rowCount) {
        CsvFile file = new CsvFile(1L, "leads.csv", columns, 10L);
        file.setId(5L);
        file.setRowCount(rowCount);
        when(files.findById(5L)).thenReturn(Optional.of(file));
        when(members.existsById(new WorkspaceMemberId(1L, 10L))).thenReturn(true);
        return file;
    }

    private LeadRow row(Long id, int pos, Map<String, String> data) {
        LeadRow r = new LeadRow(5L, pos, data, 10L);
        ReflectionTestUtils.setField(r, "id", id);
        return r;
    }

    @Test
    void scanDuplicates_groupsMatchingKeysAndCountsRemovable() {
        sampleFile(List.of("Website"), 3);
        LeadRow r1 = row(1L, 1024, Map.of("Website", "https://www.acme.com/a"));
        LeadRow r2 = row(2L, 2048, Map.of("Website", "http://acme.com/b"));
        LeadRow r3 = row(3L, 3072, Map.of("Website", "https://beta.com"));
        when(rows.findByFileIdAndDeletedFalseOrderByPositionAsc(5L)).thenReturn(List.of(r1, r2, r3));

        DuplicateScanDto scan = service.scanDuplicates(5L, 10L, DuplicateKey.DOMAIN);

        assertThat(scan.removable()).isEqualTo(1);
        assertThat(scan.groups()).hasSize(1);
        assertThat(scan.groups().get(0).key()).isEqualTo("acme.com");
        assertThat(scan.groups().get(0).rowIds()).containsExactly(1L, 2L);
    }

    @Test
    void purgeDuplicates_keepsFirstSoftDeletesRestAndUpdatesRowCount() {
        CsvFile file = sampleFile(List.of("Email"), 3);
        LeadRow r1 = row(1L, 1024, Map.of("Email", "a@acme.test"));
        LeadRow r2 = row(2L, 2048, Map.of("Email", "A@acme.test "));
        LeadRow r3 = row(3L, 3072, Map.of("Email", "b@beta.test"));
        when(rows.findByFileIdAndDeletedFalseOrderByPositionAsc(5L)).thenReturn(List.of(r1, r2, r3));

        CleanResultDto res = service.purgeDuplicates(5L, 10L, DuplicateKey.EMAIL);

        assertThat(res.affected()).isEqualTo(1);
        assertThat(r1.isDeleted()).isFalse();
        assertThat(r2.isDeleted()).isTrue();
        assertThat(file.getRowCount()).isEqualTo(2);
        verify(rows).saveAll(List.of(r2));
        verify(files, atLeastOnce()).save(file);
        verify(events).publishEvent(any(ActivityEvent.class));
        assertThat(registry.counter("csvlighthouse_cleanup_operations_total", "type", "duplicates").count())
                .isEqualTo(1.0);
    }

    @Test
    void stripTracking_updatesOnlyRowsWithTrackingParams() {
        sampleFile(List.of("Website"), 2);
        LeadRow dirty = row(1L, 1024, Map.of("Website", "https://acme.test/?utm_source=ad&id=7"));
        LeadRow clean = row(2L, 2048, Map.of("Website", "https://beta.test/?id=8"));
        when(rows.findByFileIdAndDeletedFalseOrderByPositionAsc(5L)).thenReturn(List.of(dirty, clean));

        CleanResultDto res = service.stripTracking(5L, 10L);

        assertThat(res.affected()).isEqualTo(1);
        assertThat(dirty.getData().get("Website")).isEqualTo("https://acme.test/?id=7");
        verify(rows).saveAll(List.of(dirty));
        verify(events).publishEvent(any(ActivityEvent.class));
    }

    @Test
    void extractDomain_addsDefaultTargetColumnAndRejectsMissingSourceColumn() {
        CsvFile file = sampleFile(List.of("Website"), 1);
        LeadRow r1 = row(1L, 1024, Map.of("Website", "https://www.acme.test/pricing"));
        when(rows.findByFileIdAndDeletedFalseOrderByPositionAsc(5L)).thenReturn(List.of(r1));

        CleanResultDto res = service.extractDomain(5L, 10L, new ExtractDomainRequest("Website", null));

        assertThat(res.affected()).isEqualTo(1);
        assertThat(file.getColumns()).containsExactly("Website", "Clean Domain");
        assertThat(r1.getData().get("Clean Domain")).isEqualTo("acme.test");

        assertThatThrownBy(() -> service.extractDomain(5L, 10L, new ExtractDomainRequest("Missing", "Domain")))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void findReplace_replacesTextAndRejectsMissingTargetColumn() {
        sampleFile(List.of("Company", "Notes"), 1);
        LeadRow r1 = row(1L, 1024, Map.of("Company", "Acme LLC", "Notes", "LLC partner"));
        when(rows.findByFileIdAndDeletedFalseOrderByPositionAsc(5L)).thenReturn(List.of(r1));

        CleanResultDto res = service.findReplace(5L, 10L, new FindReplaceRequest("LLC", "Inc", "Company", true));

        assertThat(res.affected()).isEqualTo(1);
        assertThat(r1.getData().get("Company")).isEqualTo("Acme Inc");
        assertThat(r1.getData().get("Notes")).isEqualTo("LLC partner");

        assertThatThrownBy(() -> service.findReplace(5L, 10L, new FindReplaceRequest("a", "b", "Nope", false)))
                .isInstanceOf(BadRequestException.class);
    }
}
