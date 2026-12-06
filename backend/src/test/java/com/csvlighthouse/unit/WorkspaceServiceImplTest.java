package com.csvlighthouse.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.csvlighthouse.activity.ActivityEvent;
import com.csvlighthouse.auth.entity.AppUser;
import com.csvlighthouse.auth.repository.AppUserRepository;
import com.csvlighthouse.common.exceptions.ApiException;
import com.csvlighthouse.common.exceptions.BadRequestException;
import com.csvlighthouse.common.exceptions.ForbiddenException;
import com.csvlighthouse.common.exceptions.NotFoundException;
import com.csvlighthouse.workspace.MembershipGuard;
import com.csvlighthouse.workspace.WorkspaceServiceImpl;
import com.csvlighthouse.workspace.dto.WorkspaceDto;
import com.csvlighthouse.workspace.entity.MemberRole;
import com.csvlighthouse.workspace.entity.Workspace;
import com.csvlighthouse.workspace.entity.WorkspaceMember;
import com.csvlighthouse.workspace.entity.WorkspaceMemberId;
import com.csvlighthouse.workspace.repository.WorkspaceMemberRepository;
import com.csvlighthouse.workspace.repository.WorkspaceRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class WorkspaceServiceImplTest {

    private static final Long WS = 10L;
    private static final Long OWNER = 1L;
    private static final Long MEMBER = 2L;

    @Mock
    private WorkspaceRepository workspaces;
    @Mock
    private WorkspaceMemberRepository members;
    @Mock
    private AppUserRepository users;
    @Mock
    private MembershipGuard guard;
    @Mock
    private ApplicationEventPublisher events;

    private WorkspaceServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new WorkspaceServiceImpl(workspaces, members, users, guard, events);
    }

    private static Workspace workspace(Long id, String code) {
        Workspace ws = new Workspace("Sales", code, OWNER);
        ws.setId(id);
        return ws;
    }

    private static AppUser user(Long id, String name, String email) {
        AppUser u = new AppUser(name, email, "hash");
        u.setId(id);
        return u;
    }

    private static WorkspaceMemberId mid(Long ws, Long user) {
        return new WorkspaceMemberId(ws, user);
    }

    // ---------- create ----------

    @Test
    void createSavesWorkspaceWithGeneratedInviteCodeAndOwnerMembership() {
        when(workspaces.existsByInviteCode(anyString())).thenReturn(false);
        when(workspaces.save(any(Workspace.class))).thenAnswer(inv -> {
            Workspace w = inv.getArgument(0);
            w.setId(WS);
            return w;
        });
        WorkspaceMember ownerRow = new WorkspaceMember(WS, OWNER, MemberRole.OWNER);
        when(members.findByIdWorkspaceId(WS)).thenReturn(List.of(ownerRow));
        when(users.findAllById(any())).thenReturn(List.of(user(OWNER, "Olivia", "olivia@example.com")));

        WorkspaceDto dto = service.create(OWNER, "  Sales Team  ");

        ArgumentCaptor<Workspace> savedWs = ArgumentCaptor.forClass(Workspace.class);
        verify(workspaces).save(savedWs.capture());
        assertThat(savedWs.getValue().getName()).isEqualTo("Sales Team");
        assertThat(savedWs.getValue().getOwnerId()).isEqualTo(OWNER);
        assertThat(savedWs.getValue().getInviteCode()).matches("[A-HJ-NP-Z2-9]{8}");

        ArgumentCaptor<WorkspaceMember> savedMember = ArgumentCaptor.forClass(WorkspaceMember.class);
        verify(members).save(savedMember.capture());
        assertThat(savedMember.getValue().getRole()).isEqualTo(MemberRole.OWNER);
        assertThat(savedMember.getValue().getId()).isEqualTo(mid(WS, OWNER));

        assertThat(dto.id()).isEqualTo(WS);
        assertThat(dto.name()).isEqualTo("Sales Team");
        assertThat(dto.role()).isEqualTo("OWNER");
        assertThat(dto.ownerId()).isEqualTo(OWNER);
        assertThat(dto.members()).hasSize(1);
        assertThat(dto.members().get(0).name()).isEqualTo("Olivia");
    }

    @Test
    void createRegeneratesInviteCodeUntilItIsUnique() {
        when(workspaces.existsByInviteCode(anyString())).thenReturn(true, true, false);
        when(workspaces.save(any(Workspace.class))).thenAnswer(inv -> {
            Workspace w = inv.getArgument(0);
            w.setId(WS);
            return w;
        });
        when(members.findByIdWorkspaceId(WS)).thenReturn(List.of());
        when(users.findAllById(any())).thenReturn(List.of());

        service.create(OWNER, "Sales");

        verify(workspaces, org.mockito.Mockito.times(3)).existsByInviteCode(anyString());
    }

    // ---------- get ----------

    @Test
    void getThrows403WhenCallerIsNotMember() {
        doThrow(new ForbiddenException("You are not a member of this workspace"))
                .when(guard).requireMember(WS, 99L);

        assertThatThrownBy(() -> service.get(WS, 99L))
                .isInstanceOf(ForbiddenException.class);

        verify(workspaces, never()).findById(any());
    }

    @Test
    void getThrows404WhenWorkspaceMissing() {
        when(workspaces.findById(WS)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(WS, OWNER))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Workspace not found");
    }

    // ---------- join ----------

    @Test
    void joinWithValidCodeAddsMemberAndPublishesEvent() {
        Workspace ws = workspace(WS, "ABCD2345");
        when(workspaces.findByInviteCode("ABCD2345")).thenReturn(Optional.of(ws));
        when(members.existsById(mid(WS, MEMBER))).thenReturn(false);
        when(members.findByIdWorkspaceId(WS)).thenReturn(List.of(
                new WorkspaceMember(WS, OWNER, MemberRole.OWNER),
                new WorkspaceMember(WS, MEMBER, MemberRole.MEMBER)));
        when(users.findAllById(any())).thenReturn(List.of(
                user(OWNER, "Olivia", "o@example.com"), user(MEMBER, "Max", "m@example.com")));

        WorkspaceDto dto = service.join(MEMBER, "  abcd2345 ");

        ArgumentCaptor<WorkspaceMember> saved = ArgumentCaptor.forClass(WorkspaceMember.class);
        verify(members).save(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo(MemberRole.MEMBER);
        assertThat(saved.getValue().getId()).isEqualTo(mid(WS, MEMBER));

        ArgumentCaptor<ActivityEvent> event = ArgumentCaptor.forClass(ActivityEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().getAction()).isEqualTo("MEMBER_JOINED");
        assertThat(event.getValue().getWorkspaceId()).isEqualTo(WS);
        assertThat(event.getValue().getUserId()).isEqualTo(MEMBER);

        assertThat(dto.role()).isEqualTo("MEMBER");
        assertThat(dto.members()).hasSize(2);
    }

    @Test
    void joinWhenAlreadyMemberDoesNotDuplicateOrPublishEvent() {
        Workspace ws = workspace(WS, "ABCD2345");
        when(workspaces.findByInviteCode("ABCD2345")).thenReturn(Optional.of(ws));
        when(members.existsById(mid(WS, MEMBER))).thenReturn(true);
        when(members.findByIdWorkspaceId(WS)).thenReturn(List.of(
                new WorkspaceMember(WS, MEMBER, MemberRole.MEMBER)));
        when(users.findAllById(any())).thenReturn(List.of(user(MEMBER, "Max", "m@example.com")));

        WorkspaceDto dto = service.join(MEMBER, "ABCD2345");

        verify(members, never()).save(any());
        verify(events, never()).publishEvent(any(Object.class));
        assertThat(dto.id()).isEqualTo(WS);
    }

    @Test
    void joinWithInvalidCodeThrows404() {
        when(workspaces.findByInviteCode("NOPE0000")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.join(MEMBER, "nope0000"))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Invalid invite code")
                .extracting(e -> ((ApiException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);

        verify(members, never()).save(any());
    }

    // ---------- regenerateInviteCode ----------

    @Test
    void regenerateInviteCodeAsOwnerChangesCode() {
        Workspace ws = workspace(WS, "OLDCODE2");
        when(workspaces.findById(WS)).thenReturn(Optional.of(ws));
        when(workspaces.existsByInviteCode(anyString())).thenReturn(false);
        when(workspaces.save(ws)).thenReturn(ws);
        when(members.findByIdWorkspaceId(WS)).thenReturn(List.of(
                new WorkspaceMember(WS, OWNER, MemberRole.OWNER)));
        when(users.findAllById(any())).thenReturn(List.of(user(OWNER, "Olivia", "o@example.com")));

        WorkspaceDto dto = service.regenerateInviteCode(WS, OWNER);

        verify(guard).requireOwner(WS, OWNER);
        assertThat(ws.getInviteCode()).isNotEqualTo("OLDCODE2").matches("[A-HJ-NP-Z2-9]{8}");
        assertThat(dto.inviteCode()).isEqualTo(ws.getInviteCode());
    }

    @Test
    void regenerateInviteCodeAsNonOwnerThrows403AndKeepsCode() {
        doThrow(new ForbiddenException("Only the workspace owner can do this"))
                .when(guard).requireOwner(WS, MEMBER);

        assertThatThrownBy(() -> service.regenerateInviteCode(WS, MEMBER))
                .isInstanceOf(ForbiddenException.class)
                .extracting(e -> ((ApiException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);

        verify(workspaces, never()).save(any());
    }

    // ---------- removeMember ----------

    @Test
    void ownerCanRemoveAnotherMember() {
        WorkspaceMember target = new WorkspaceMember(WS, MEMBER, MemberRole.MEMBER);
        when(members.findById(mid(WS, MEMBER))).thenReturn(Optional.of(target));
        when(guard.isOwner(WS, OWNER)).thenReturn(true);

        service.removeMember(WS, MEMBER, OWNER);

        verify(members).delete(target);
        ArgumentCaptor<ActivityEvent> event = ArgumentCaptor.forClass(ActivityEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().getAction()).isEqualTo("MEMBER_REMOVED");
        assertThat(event.getValue().getUserId()).isEqualTo(OWNER);
    }

    @Test
    void memberCanLeaveWorkspaceThemselves() {
        WorkspaceMember self = new WorkspaceMember(WS, MEMBER, MemberRole.MEMBER);
        when(members.findById(mid(WS, MEMBER))).thenReturn(Optional.of(self));

        service.removeMember(WS, MEMBER, MEMBER);

        verify(members).delete(self);
        ArgumentCaptor<ActivityEvent> event = ArgumentCaptor.forClass(ActivityEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().getAction()).isEqualTo("MEMBER_LEFT");
    }

    @Test
    void memberCannotRemoveSomeoneElseThrows403() {
        Long other = 3L;
        WorkspaceMember target = new WorkspaceMember(WS, other, MemberRole.MEMBER);
        when(members.findById(mid(WS, other))).thenReturn(Optional.of(target));
        when(guard.isOwner(WS, MEMBER)).thenReturn(false);

        assertThatThrownBy(() -> service.removeMember(WS, other, MEMBER))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("Only the owner can remove");

        verify(members, never()).delete(any());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void ownerCannotBeRemovedOrLeaveThrows400() {
        WorkspaceMember ownerRow = new WorkspaceMember(WS, OWNER, MemberRole.OWNER);
        when(members.findById(mid(WS, OWNER))).thenReturn(Optional.of(ownerRow));

        assertThatThrownBy(() -> service.removeMember(WS, OWNER, OWNER))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("owner cannot be removed")
                .extracting(e -> ((ApiException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(members, never()).delete(any());
    }

    @Test
    void removeMemberThrows404ForUnknownTarget() {
        when(members.findById(mid(WS, 77L))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.removeMember(WS, 77L, OWNER))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Member not found");
    }

    @Test
    void removeMemberRequiresCallerToBeMember() {
        doThrow(new ForbiddenException("You are not a member of this workspace"))
                .when(guard).requireMember(WS, 99L);

        assertThatThrownBy(() -> service.removeMember(WS, MEMBER, 99L))
                .isInstanceOf(ForbiddenException.class);

        verify(members, never()).delete(any());
    }
}
