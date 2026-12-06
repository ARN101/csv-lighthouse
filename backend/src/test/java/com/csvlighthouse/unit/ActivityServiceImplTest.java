package com.csvlighthouse.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.csvlighthouse.activity.ActivityEvent;
import com.csvlighthouse.activity.ActivityEventListener;
import com.csvlighthouse.activity.ActivityServiceImpl;
import com.csvlighthouse.activity.dto.ActivityDto;
import com.csvlighthouse.activity.entity.ActivityLog;
import com.csvlighthouse.activity.repository.ActivityLogRepository;
import com.csvlighthouse.auth.entity.AppUser;
import com.csvlighthouse.auth.repository.AppUserRepository;
import com.csvlighthouse.common.AppMetrics;
import com.csvlighthouse.file.repository.CsvFileRepository;
import com.csvlighthouse.workspace.MembershipGuard;
import com.csvlighthouse.workspace.entity.WorkspaceMemberId;
import com.csvlighthouse.workspace.repository.WorkspaceMemberRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class ActivityServiceImplTest {

    @Mock private ActivityLogRepository logs;
    @Mock private AppUserRepository users;
    @Mock private WorkspaceMemberRepository members;
    @Mock private CsvFileRepository files;

    private ActivityServiceImpl service;
    private SimpleMeterRegistry registry;
    private ActivityEventListener listener;

    @BeforeEach
    void setUp() {
        MembershipGuard guard = new MembershipGuard(members, files);
        service = new ActivityServiceImpl(logs, users, guard);
        registry = new SimpleMeterRegistry();
        listener = new ActivityEventListener(service, new AppMetrics(registry));
    }

    @Test
    void record_truncatesDetailsTo300Characters() {
        String longDetails = "x".repeat(350);
        ActivityEvent event = ActivityEvent.builder()
                .workspaceId(1L).fileId(5L).userId(10L)
                .action("FILE_UPLOADED").details(longDetails).build();

        service.record(event);

        ArgumentCaptor<ActivityLog> captor = ArgumentCaptor.forClass(ActivityLog.class);
        verify(logs).save(captor.capture());
        assertThat(captor.getValue().getDetails()).hasSize(300);
        assertThat(captor.getValue().getAction()).isEqualTo("FILE_UPLOADED");
    }

    @Test
    void list_clampsPaginationAndMapsUserNamesWithUnknownFallback() {
        when(members.existsById(new WorkspaceMemberId(1L, 10L))).thenReturn(true);
        ActivityLog l1 = new ActivityLog(1L, 5L, 10L, "FILE_UPLOADED", "Uploaded leads.csv");
        ActivityLog l2 = new ActivityLog(1L, 5L, 99L, "ROW_STATUS_CHANGED", "Set a lead to HOT");
        when(logs.findByWorkspaceIdOrderByCreatedAtDescIdDesc(1L, PageRequest.of(0, 100)))
                .thenReturn(new PageImpl<>(List.of(l1, l2)));

        AppUser nihad = new AppUser("Nihad", "nihad@example.com", "hash");
        nihad.setId(10L);
        when(users.findAllById(List.of(10L, 99L))).thenReturn(List.of(nihad));

        List<ActivityDto> feed = service.list(1L, 10L, -2, 500);

        assertThat(feed).hasSize(2);
        assertThat(feed.get(0).userName()).isEqualTo("Nihad");
        assertThat(feed.get(0).action()).isEqualTo("FILE_UPLOADED");
        assertThat(feed.get(1).userName()).isEqualTo("Unknown");
        assertThat(feed.get(1).details()).isEqualTo("Set a lead to HOT");
    }

    @Test
    void listener_recordsEventAndIncrementsMetricCounter() {
        ActivityEvent event = ActivityEvent.builder()
                .workspaceId(1L).fileId(5L).userId(10L)
                .action("DOMAIN_EXTRACTED").details("Extracted domains").build();

        listener.on(event);

        verify(logs).save(any(ActivityLog.class));
        assertThat(registry.counter("csvlighthouse_activity_events_total", "action", "DOMAIN_EXTRACTED").count())
                .isEqualTo(1.0);
    }
}
