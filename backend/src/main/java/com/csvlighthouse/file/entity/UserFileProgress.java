package com.csvlighthouse.file.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "user_file_progress")
public class UserFileProgress {
    @EmbeddedId
    private UserFileProgressId id;
    private int lastRowIndex;

    protected UserFileProgress() { }

    public UserFileProgress(Long userId, Long fileId, int lastRowIndex) {
        this.id = new UserFileProgressId(userId, fileId);
        this.lastRowIndex = lastRowIndex;
    }

    public int getLastRowIndex() { return lastRowIndex; }
    public void setLastRowIndex(int lastRowIndex) { this.lastRowIndex = lastRowIndex; }
}
