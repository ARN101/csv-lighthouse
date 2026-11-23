package com.csvlighthouse.lead.repository;

import com.csvlighthouse.lead.entity.LeadRow;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LeadRowRepository extends JpaRepository<LeadRow, Long> {

    List<LeadRow> findByFileIdAndDeletedFalseOrderByPositionAsc(Long fileId);

    /** Rows changed after a moment, including soft-deleted ones (so pollers learn about deletions). */
    List<LeadRow> findByFileIdAndUpdatedAtAfterOrderByPositionAsc(Long fileId, Instant since);

    List<LeadRow> findByIdInAndFileIdAndDeletedFalse(Collection<Long> ids, Long fileId);

    @Query("select coalesce(max(r.position), 0) from LeadRow r where r.fileId = :fileId")
    int maxPosition(@Param("fileId") Long fileId);

    @Query("select coalesce(min(r.position), 0) from LeadRow r where r.fileId = :fileId and r.deleted = false and r.position > :after")
    int nextPositionAfter(@Param("fileId") Long fileId, @Param("after") int after);
}
