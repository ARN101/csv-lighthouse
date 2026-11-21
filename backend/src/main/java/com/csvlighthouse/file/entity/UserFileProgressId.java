package com.csvlighthouse.file.entity;

import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

@Embeddable
public class UserFileProgressId implements Serializable {
    private Long userId;
    private Long fileId;

    protected UserFileProgressId() { }

    public UserFileProgressId(Long userId, Long fileId) {
        this.userId = userId;
        this.fileId = fileId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof UserFileProgressId that)) return false;
        return Objects.equals(userId, that.userId) && Objects.equals(fileId, that.fileId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(userId, fileId);
    }
}
