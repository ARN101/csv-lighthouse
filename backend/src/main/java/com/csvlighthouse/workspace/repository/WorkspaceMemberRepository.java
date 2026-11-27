package com.csvlighthouse.workspace.repository;

import com.csvlighthouse.workspace.entity.WorkspaceMember;
import com.csvlighthouse.workspace.entity.WorkspaceMemberId;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkspaceMemberRepository extends JpaRepository<WorkspaceMember, WorkspaceMemberId> {
    List<WorkspaceMember> findByIdWorkspaceId(Long workspaceId);
    long countByIdWorkspaceId(Long workspaceId);
}
