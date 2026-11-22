package com.csvlighthouse.workspace.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "workspace")
public class Workspace {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String inviteCode;
    private Long ownerId;
    private Instant createdAt = Instant.now();

    protected Workspace() { }

    public Workspace(String name, String inviteCode, Long ownerId) {
        this.name = name;
        this.inviteCode = inviteCode;
        this.ownerId = ownerId;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public String getInviteCode() { return inviteCode; }
    public void setInviteCode(String inviteCode) { this.inviteCode = inviteCode; }
    public Long getOwnerId() { return ownerId; }
    public Instant getCreatedAt() { return createdAt; }
}
