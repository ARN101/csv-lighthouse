package com.csvlighthouse.workspace;

import com.csvlighthouse.common.exceptions.ForbiddenException;
import com.csvlighthouse.common.exceptions.NotFoundException;
import com.csvlighthouse.file.entity.CsvFile;
import com.csvlighthouse.file.repository.CsvFileRepository;
import com.csvlighthouse.workspace.entity.MemberRole;
import com.csvlighthouse.workspace.entity.WorkspaceMemberId;
import com.csvlighthouse.workspace.repository.WorkspaceMemberRepository;
import org.springframework.stereotype.Component;

/** Single responsibility: decide if a user may touch a workspace or a file. Called on every scoped request. */
@Component
public class MembershipGuard {

    private final WorkspaceMemberRepository members;
    private final CsvFileRepository files;

    public MembershipGuard(WorkspaceMemberRepository members, CsvFileRepository files) {
        this.members = members;
        this.files = files;
    }

    public void requireMember(Long workspaceId, Long userId) {
        if (!members.existsById(new WorkspaceMemberId(workspaceId, userId))) {
            throw new ForbiddenException("You are not a member of this workspace");
        }
    }

    public void requireOwner(Long workspaceId, Long userId) {
        boolean owner = members.findById(new WorkspaceMemberId(workspaceId, userId))
                .map(m -> m.getRole() == MemberRole.OWNER).orElse(false);
        if (!owner) {
            throw new ForbiddenException("Only the workspace owner can do this");
        }
    }

    public boolean isOwner(Long workspaceId, Long userId) {
        return members.findById(new WorkspaceMemberId(workspaceId, userId))
                .map(m -> m.getRole() == MemberRole.OWNER).orElse(false);
    }

    /** Loads a file and checks the user belongs to its workspace. */
    public CsvFile requireFileAccess(Long fileId, Long userId) {
        CsvFile file = files.findById(fileId).orElseThrow(() -> new NotFoundException("File not found"));
        requireMember(file.getWorkspaceId(), userId);
        return file;
    }
}
