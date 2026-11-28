package com.csvlighthouse.file.repository;

import com.csvlighthouse.file.entity.UserFileProgress;
import com.csvlighthouse.file.entity.UserFileProgressId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserFileProgressRepository extends JpaRepository<UserFileProgress, UserFileProgressId> {
}
