package com.csvlighthouse.workspace.dto;

import java.util.List;

public record WorkspaceDto(Long id, String name, String inviteCode, String role, Long ownerId,
                           List<MemberDto> members) {
}
