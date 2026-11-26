package com.csvlighthouse.activity.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "activity_log")
public class ActivityLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long workspaceId;
    private Long fileId;
    private Long userId;
    private String action;
    private String details;
    private Instant createdAt = Instant.now();

    protected ActivityLog() { }

    public ActivityLog(Long workspaceId, Long fileId, Long userId, String action, String details) {
        this.workspaceId = workspaceId;
        this.fileId = fileId;
        this.userId = userId;
        this.action = action;
        this.details = details;
    }

    public Long getId() { return id; }
    public Long getWorkspaceId() { return workspaceId; }
    public Long getFileId() { return fileId; }
    public Long getUserId() { return userId; }
    public String getAction() { return action; }
    public String getDetails() { return details; }
    public Instant getCreatedAt() { return createdAt; }
}
