package com.csvlighthouse.workspace;

import com.csvlighthouse.workspace.dto.WorkspaceDto;
import com.csvlighthouse.workspace.dto.WorkspaceSummaryDto;
import java.util.List;

public interface WorkspaceService {
    List<WorkspaceSummaryDto> list(Long userId);
    WorkspaceDto create(Long userId, String name);
    WorkspaceDto get(Long workspaceId, Long userId);
    WorkspaceDto join(Long userId, String inviteCode);
    WorkspaceDto regenerateInviteCode(Long workspaceId, Long userId);
    void removeMember(Long workspaceId, Long targetUserId, Long callerId);
}
