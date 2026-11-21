package com.csvlighthouse.lead.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "lead_row")
public class LeadRow {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long fileId;
    private int position;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, String> data = new HashMap<>();
    @Enumerated(EnumType.STRING)
    private LeadStatus status;
    private boolean visited;
    @Version
    private int version;           // optimistic locking
    private Long updatedBy;
    private Instant updatedAt = Instant.now();
    private boolean deleted;

    protected LeadRow() { }

    public LeadRow(Long fileId, int position, Map<String, String> data, Long updatedBy) {
        this.fileId = fileId;
        this.position = position;
        this.data = new HashMap<>(data);
        this.updatedBy = updatedBy;
    }

    public Long getId() { return id; }
    public Long getFileId() { return fileId; }
    public int getPosition() { return position; }
    public void setPosition(int position) { this.position = position; }
    public Map<String, String> getData() { return data; }
    /** Always assign a new map so Hibernate notices the change. */
    public void setData(Map<String, String> data) { this.data = new HashMap<>(data); }
    public LeadStatus getStatus() { return status; }
    public void setStatus(LeadStatus status) { this.status = status; }
    public boolean isVisited() { return visited; }
    public void setVisited(boolean visited) { this.visited = visited; }
    public int getVersion() { return version; }
    public Long getUpdatedBy() { return updatedBy; }
    public Instant getUpdatedAt() { return updatedAt; }
    public boolean isDeleted() { return deleted; }
    public void setDeleted(boolean deleted) { this.deleted = deleted; }

    /** Marks the row as just changed by a user so other members' pollers pick it up. */
    public void touch(Long userId) {
        this.updatedBy = userId;
        this.updatedAt = Instant.now();
    }
}
