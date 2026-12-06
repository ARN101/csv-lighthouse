package com.csvlighthouse.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.csvlighthouse.common.exceptions.ApiException;
import com.csvlighthouse.common.exceptions.ForbiddenException;
import com.csvlighthouse.common.exceptions.NotFoundException;
import com.csvlighthouse.file.entity.CsvFile;
import com.csvlighthouse.file.repository.CsvFileRepository;
import com.csvlighthouse.workspace.MembershipGuard;
import com.csvlighthouse.workspace.entity.MemberRole;
import com.csvlighthouse.workspace.entity.WorkspaceMember;
import com.csvlighthouse.workspace.entity.WorkspaceMemberId;
import com.csvlighthouse.workspace.repository.WorkspaceMemberRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class MembershipGuardTest {

    private static final Long WS = 10L;
    private static final Long USER = 1L;

    @Mock
    private WorkspaceMemberRepository members;
    @Mock
    private CsvFileRepository files;

    private MembershipGuard guard;

    @BeforeEach
    void setUp() {
        guard = new MembershipGuard(members, files);
    }

    private static WorkspaceMemberId id(Long ws, Long user) {
        return new WorkspaceMemberId(ws, user);
    }

    private static WorkspaceMember member(Long ws, Long user, MemberRole role) {
        return new WorkspaceMember(ws, user, role);
    }

    // ---------- requireMember ----------

    @Test
    void requireMemberPassesForMember() {
        when(members.existsById(id(WS, USER))).thenReturn(true);

        assertThatCode(() -> guard.requireMember(WS, USER)).doesNotThrowAnyException();
    }

    @Test
    void requireMemberThrows403ForNonMember() {
        when(members.existsById(id(WS, USER))).thenReturn(false);

        assertThatThrownBy(() -> guard.requireMember(WS, USER))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("not a member")
                .extracting(e -> ((ApiException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    // ---------- requireOwner ----------

    @Test
    void requireOwnerPassesForOwner() {
        when(members.findById(id(WS, USER))).thenReturn(Optional.of(member(WS, USER, MemberRole.OWNER)));

        assertThatCode(() -> guard.requireOwner(WS, USER)).doesNotThrowAnyException();
    }

    @Test
    void requireOwnerThrows403ForPlainMember() {
        when(members.findById(id(WS, USER))).thenReturn(Optional.of(member(WS, USER, MemberRole.MEMBER)));

        assertThatThrownBy(() -> guard.requireOwner(WS, USER))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("Only the workspace owner")
                .extracting(e -> ((ApiException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void requireOwnerThrows403ForNonMember() {
        when(members.findById(id(WS, USER))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> guard.requireOwner(WS, USER))
                .isInstanceOf(ForbiddenException.class);
    }

    // ---------- isOwner ----------

    @Test
    void isOwnerReflectsRole() {
        when(members.findById(id(WS, 1L))).thenReturn(Optional.of(member(WS, 1L, MemberRole.OWNER)));
        when(members.findById(id(WS, 2L))).thenReturn(Optional.of(member(WS, 2L, MemberRole.MEMBER)));
        when(members.findById(id(WS, 3L))).thenReturn(Optional.empty());

        assertThat(guard.isOwner(WS, 1L)).isTrue();
        assertThat(guard.isOwner(WS, 2L)).isFalse();
        assertThat(guard.isOwner(WS, 3L)).isFalse();
    }

    // ---------- requireFileAccess ----------

    @Test
    void requireFileAccessReturnsFileForMember() {
        CsvFile file = new CsvFile(WS, "leads.csv", List.of("name", "email"), 5L);
        when(files.findById(100L)).thenReturn(Optional.of(file));
        when(members.existsById(id(WS, USER))).thenReturn(true);

        assertThat(guard.requireFileAccess(100L, USER)).isSameAs(file);
    }

    @Test
    void requireFileAccessThrows404WhenFileMissing() {
        when(files.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> guard.requireFileAccess(404L, USER))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("File not found")
                .extracting(e -> ((ApiException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);

        verify(members, never()).existsById(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void requireFileAccessThrows403WhenUserNotInFileWorkspace() {
        CsvFile file = new CsvFile(WS, "leads.csv", List.of("name"), 5L);
        when(files.findById(100L)).thenReturn(Optional.of(file));
        when(members.existsById(id(WS, USER))).thenReturn(false);

        assertThatThrownBy(() -> guard.requireFileAccess(100L, USER))
                .isInstanceOf(ForbiddenException.class)
                .extracting(e -> ((ApiException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }
}
