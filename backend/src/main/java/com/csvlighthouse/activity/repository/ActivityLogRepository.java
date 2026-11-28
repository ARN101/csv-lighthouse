package com.csvlighthouse.activity.repository;

import com.csvlighthouse.activity.entity.ActivityLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {
    Page<ActivityLog> findByWorkspaceIdOrderByCreatedAtDescIdDesc(Long workspaceId, Pageable pageable);
}
