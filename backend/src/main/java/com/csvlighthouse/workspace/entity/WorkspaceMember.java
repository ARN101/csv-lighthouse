package com.csvlighthouse.workspace.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "workspace_member")
public class WorkspaceMember {
    @EmbeddedId
    private WorkspaceMemberId id;
    @Enumerated(EnumType.STRING)
    private MemberRole role;
    private Instant joinedAt = Instant.now();

    protected WorkspaceMember() { }

    public WorkspaceMember(Long workspaceId, Long userId, MemberRole role) {
        this.id = new WorkspaceMemberId(workspaceId, userId);
        this.role = role;
    }

    public WorkspaceMemberId getId() { return id; }
    public MemberRole getRole() { return role; }
    public Instant getJoinedAt() { return joinedAt; }
}
