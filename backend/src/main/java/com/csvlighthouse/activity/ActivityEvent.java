package com.csvlighthouse.activity;

/** Event published by services (Observer pattern). Built with a Builder. */
public class ActivityEvent {
    private final Long workspaceId;
    private final Long fileId;
    private final Long userId;
    private final String action;
    private final String details;

    private ActivityEvent(Builder b) {
        this.workspaceId = b.workspaceId;
        this.fileId = b.fileId;
        this.userId = b.userId;
        this.action = b.action;
        this.details = b.details;
    }

    public Long getWorkspaceId() { return workspaceId; }
    public Long getFileId() { return fileId; }
    public Long getUserId() { return userId; }
    public String getAction() { return action; }
    public String getDetails() { return details; }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Long workspaceId;
        private Long fileId;
        private Long userId;
        private String action;
        private String details;

        public Builder workspaceId(Long v) { this.workspaceId = v; return this; }
        public Builder fileId(Long v) { this.fileId = v; return this; }
        public Builder userId(Long v) { this.userId = v; return this; }
        public Builder action(String v) { this.action = v; return this; }
        public Builder details(String v) { this.details = v; return this; }
        public ActivityEvent build() { return new ActivityEvent(this); }
    }
}
