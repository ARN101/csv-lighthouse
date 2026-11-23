package com.csvlighthouse.workspace;

import com.csvlighthouse.auth.entity.AppUser;
import com.csvlighthouse.auth.repository.AppUserRepository;
import com.csvlighthouse.common.exceptions.ForbiddenException;
import com.csvlighthouse.common.exceptions.NotFoundException;
import com.csvlighthouse.workspace.dto.*;
import com.csvlighthouse.workspace.entity.MemberRole;
import com.csvlighthouse.workspace.entity.Workspace;
import com.csvlighthouse.workspace.entity.WorkspaceMember;
import com.csvlighthouse.workspace.entity.WorkspaceMemberId;
import com.csvlighthouse.workspace.repository.WorkspaceMemberRepository;
import com.csvlighthouse.workspace.repository.WorkspaceRepository;
import java.security.SecureRandom;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkspaceServiceImpl implements WorkspaceService {

    private final WorkspaceRepository workspaceRepo;
    private final WorkspaceMemberRepository memberRepo;
    private final AppUserRepository userRepo;
    private final SecureRandom random = new SecureRandom();

    public WorkspaceServiceImpl(WorkspaceRepository workspaceRepo,
                                WorkspaceMemberRepository memberRepo,
                                AppUserRepository userRepo) {
        this.workspaceRepo = workspaceRepo;
        this.memberRepo = memberRepo;
        this.userRepo = userRepo;
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkspaceSummaryDto> listForUser(Long userId) {
        return memberRepo.findAllByIdUserId(userId).stream()
                .map(m -> {
                    Workspace w = workspaceRepo.findById(m.getId().getWorkspaceId()).orElseThrow();
                    return new WorkspaceSummaryDto(w.getId(), w.getName(), m.getRole(), 1, w.getCreatedAt());
                })
                .toList();
    }

    @Override
    @Transactional
    public WorkspaceDto create(Long userId, CreateWorkspaceRequest request) {
        AppUser user = userRepo.findById(userId).orElseThrow(() -> new NotFoundException("User not found"));
        Workspace w = new Workspace();
        w.setName(request.name().trim());
        w.setInviteCode(genCode());
        w = workspaceRepo.save(w);
        WorkspaceMember member = new WorkspaceMember(new WorkspaceMemberId(w.getId(), user.getId()), MemberRole.OWNER);
        memberRepo.save(member);
        return new WorkspaceDto(w.getId(), w.getName(), w.getInviteCode(), MemberRole.OWNER,
                List.of(new MemberDto(user.getId(), user.getName(), user.getEmail(), MemberRole.OWNER, member.getJoinedAt())),
                w.getCreatedAt());
    }

    @Override
    @Transactional(readOnly = true)
    public WorkspaceDto get(Long workspaceId, Long userId) {
        WorkspaceMember me = memberRepo.findById(new WorkspaceMemberId(workspaceId, userId))
                .orElseThrow(() -> new ForbiddenException("Not a workspace member"));
        Workspace w = workspaceRepo.findById(workspaceId).orElseThrow(() -> new NotFoundException("Workspace not found"));
        List<MemberDto> members = memberRepo.findAllByIdWorkspaceId(workspaceId).stream()
                .map(m -> {
                    AppUser u = userRepo.findById(m.getId().getUserId()).orElseThrow();
                    return new MemberDto(u.getId(), u.getName(), u.getEmail(), m.getRole(), m.getJoinedAt());
                }).toList();
        return new WorkspaceDto(w.getId(), w.getName(), w.getInviteCode(), me.getRole(), members, w.getCreatedAt());
    }

    @Override
    @Transactional
    public WorkspaceSummaryDto join(Long userId, JoinRequest request) {
        Workspace w = workspaceRepo.findByInviteCode(request.inviteCode().trim().toUpperCase())
                .orElseThrow(() -> new NotFoundException("Invalid invite code"));
        WorkspaceMemberId id = new WorkspaceMemberId(w.getId(), userId);
        if (!memberRepo.existsById(id)) {
            memberRepo.save(new WorkspaceMember(id, MemberRole.MEMBER));
        }
        return new WorkspaceSummaryDto(w.getId(), w.getName(), MemberRole.MEMBER, 1, w.getCreatedAt());
    }

    @Override
    @Transactional
    public String regenerateInviteCode(Long workspaceId, Long userId) {
        WorkspaceMember me = memberRepo.findById(new WorkspaceMemberId(workspaceId, userId))
                .orElseThrow(() -> new ForbiddenException("Not a workspace member"));
        if (me.getRole() != MemberRole.OWNER) {
            throw new ForbiddenException("Only owner can rotate invite code");
        }
        Workspace w = workspaceRepo.findById(workspaceId).orElseThrow();
        w.setInviteCode(genCode());
        workspaceRepo.save(w);
        return w.getInviteCode();
    }

    @Override
    @Transactional
    public void removeMember(Long workspaceId, Long actingUserId, Long targetUserId) {
        WorkspaceMember me = memberRepo.findById(new WorkspaceMemberId(workspaceId, actingUserId))
                .orElseThrow(() -> new ForbiddenException("Not a workspace member"));
        if (me.getRole() != MemberRole.OWNER) {
            throw new ForbiddenException("Only owner can remove members");
        }
        memberRepo.deleteById(new WorkspaceMemberId(workspaceId, targetUserId));
    }

    private String genCode() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder sb = new StringBuilder(8);
        for (int i = 0; i < 8; i++) sb.append(chars.charAt(random.nextInt(chars.length())));
        return sb.toString();
    }
}
