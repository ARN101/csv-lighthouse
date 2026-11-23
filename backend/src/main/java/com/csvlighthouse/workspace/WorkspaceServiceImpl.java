package com.csvlighthouse.workspace;

import com.csvlighthouse.activity.ActivityEvent;
import com.csvlighthouse.auth.entity.AppUser;
import com.csvlighthouse.auth.repository.AppUserRepository;
import com.csvlighthouse.common.exceptions.BadRequestException;
import com.csvlighthouse.common.exceptions.ForbiddenException;
import com.csvlighthouse.common.exceptions.NotFoundException;
import com.csvlighthouse.workspace.dto.MemberDto;
import com.csvlighthouse.workspace.dto.WorkspaceDto;
import com.csvlighthouse.workspace.dto.WorkspaceSummaryDto;
import com.csvlighthouse.workspace.entity.MemberRole;
import com.csvlighthouse.workspace.entity.Workspace;
import com.csvlighthouse.workspace.entity.WorkspaceMember;
import com.csvlighthouse.workspace.entity.WorkspaceMemberId;
import com.csvlighthouse.workspace.repository.WorkspaceMemberRepository;
import com.csvlighthouse.workspace.repository.WorkspaceRepository;
import java.security.SecureRandom;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkspaceServiceImpl implements WorkspaceService {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final WorkspaceRepository workspaces;
    private final WorkspaceMemberRepository members;
    private final AppUserRepository users;
    private final MembershipGuard guard;
    private final ApplicationEventPublisher events;

    public WorkspaceServiceImpl(WorkspaceRepository workspaces, WorkspaceMemberRepository members,
                                AppUserRepository users, MembershipGuard guard, ApplicationEventPublisher events) {
        this.workspaces = workspaces;
        this.members = members;
        this.users = users;
        this.guard = guard;
        this.events = events;
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkspaceSummaryDto> list(Long userId) {
        return workspaces.findAllForUser(userId).stream().map(w -> new WorkspaceSummaryDto(
                w.getId(), w.getName(), roleOf(w.getId(), userId),
                members.countByIdWorkspaceId(w.getId()), w.getCreatedAt())).toList();
    }

    @Override
    @Transactional
    public WorkspaceDto create(Long userId, String name) {
        Workspace ws = workspaces.save(new Workspace(name.trim(), newInviteCode(), userId));
        members.save(new WorkspaceMember(ws.getId(), userId, MemberRole.OWNER));
        return toDto(ws, userId);
    }

    @Override
    @Transactional(readOnly = true)
    public WorkspaceDto get(Long workspaceId, Long userId) {
        guard.requireMember(workspaceId, userId);
        Workspace ws = workspaces.findById(workspaceId).orElseThrow(() -> new NotFoundException("Workspace not found"));
        return toDto(ws, userId);
    }

    @Override
    @Transactional
    public WorkspaceDto join(Long userId, String inviteCode) {
        Workspace ws = workspaces.findByInviteCode(inviteCode.trim().toUpperCase())
                .orElseThrow(() -> new NotFoundException("Invalid invite code"));
        if (!members.existsById(new WorkspaceMemberId(ws.getId(), userId))) {
            members.save(new WorkspaceMember(ws.getId(), userId, MemberRole.MEMBER));
            events.publishEvent(ActivityEvent.builder().workspaceId(ws.getId()).userId(userId)
                    .action("MEMBER_JOINED").details("Joined the workspace").build());
        }
        return toDto(ws, userId);
    }

    @Override
    @Transactional
    public WorkspaceDto regenerateInviteCode(Long workspaceId, Long userId) {
        guard.requireOwner(workspaceId, userId);
        Workspace ws = workspaces.findById(workspaceId).orElseThrow(() -> new NotFoundException("Workspace not found"));
        ws.setInviteCode(newInviteCode());
        return toDto(workspaces.save(ws), userId);
    }

    @Override
    @Transactional
    public void removeMember(Long workspaceId, Long targetUserId, Long callerId) {
        guard.requireMember(workspaceId, callerId);
        WorkspaceMemberId targetId = new WorkspaceMemberId(workspaceId, targetUserId);
        WorkspaceMember target = members.findById(targetId).orElseThrow(() -> new NotFoundException("Member not found"));
        if (target.getRole() == MemberRole.OWNER) {
            throw new BadRequestException("The owner cannot be removed or leave the workspace");
        }
        boolean leaving = targetUserId.equals(callerId);
        if (!leaving && !guard.isOwner(workspaceId, callerId)) {
            throw new ForbiddenException("Only the owner can remove other members");
        }
        members.delete(target);
        events.publishEvent(ActivityEvent.builder().workspaceId(workspaceId).userId(callerId)
                .action(leaving ? "MEMBER_LEFT" : "MEMBER_REMOVED").details(leaving ? "Left the workspace" : "Removed a member").build());
    }

    private String roleOf(Long workspaceId, Long userId) {
        return members.findById(new WorkspaceMemberId(workspaceId, userId))
                .map(m -> m.getRole().name()).orElse("MEMBER");
    }

    private WorkspaceDto toDto(Workspace ws, Long userId) {
        List<WorkspaceMember> list = members.findByIdWorkspaceId(ws.getId());
        Map<Long, AppUser> byId = users.findAllById(list.stream().map(m -> m.getId().getUserId()).toList())
                .stream().collect(Collectors.toMap(AppUser::getId, Function.identity()));
        List<MemberDto> dtos = list.stream().map(m -> {
            AppUser u = byId.get(m.getId().getUserId());
            return new MemberDto(m.getId().getUserId(), u == null ? "Unknown" : u.getName(),
                    u == null ? "" : u.getEmail(), m.getRole().name(), m.getJoinedAt());
        }).toList();
        String role = list.stream().filter(m -> m.getId().getUserId().equals(userId))
                .map(m -> m.getRole().name()).findFirst().orElse("MEMBER");
        return new WorkspaceDto(ws.getId(), ws.getName(), ws.getInviteCode(), role, ws.getOwnerId(), dtos);
    }

    private String newInviteCode() {
        String code;
        do {
            StringBuilder sb = new StringBuilder(8);
            for (int i = 0; i < 8; i++) {
                sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
            }
            code = sb.toString();
        } while (workspaces.existsByInviteCode(code));
        return code;
    }
}
