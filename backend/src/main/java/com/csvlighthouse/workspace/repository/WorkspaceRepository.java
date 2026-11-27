package com.csvlighthouse.workspace.repository;

import com.csvlighthouse.workspace.entity.Workspace;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WorkspaceRepository extends JpaRepository<Workspace, Long> {
    Optional<Workspace> findByInviteCode(String inviteCode);
    boolean existsByInviteCode(String inviteCode);

    @Query("select w from Workspace w where w.id in "
            + "(select m.id.workspaceId from WorkspaceMember m where m.id.userId = :userId) order by w.createdAt desc")
    List<Workspace> findAllForUser(@Param("userId") Long userId);
}
