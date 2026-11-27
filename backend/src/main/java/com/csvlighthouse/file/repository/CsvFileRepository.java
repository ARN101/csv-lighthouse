package com.csvlighthouse.file.repository;

import com.csvlighthouse.file.entity.CsvFile;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CsvFileRepository extends JpaRepository<CsvFile, Long> {
    List<CsvFile> findByWorkspaceIdOrderByUploadedAtDesc(Long workspaceId);
}
