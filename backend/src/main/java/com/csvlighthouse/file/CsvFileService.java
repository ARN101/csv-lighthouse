package com.csvlighthouse.file;

import com.csvlighthouse.file.dto.CsvFileDto;
import com.csvlighthouse.file.dto.UpdateFileRequest;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

public interface CsvFileService {
    List<CsvFileDto> list(Long workspaceId, Long userId);
    CsvFileDto upload(Long workspaceId, Long userId, MultipartFile file);
    CsvFileDto get(Long fileId, Long userId);
    CsvFileDto update(Long fileId, Long userId, UpdateFileRequest request);
    void delete(Long fileId, Long userId);
    CsvFileDto addColumn(Long fileId, Long userId, String name, String afterColumn);
    CsvFileDto deleteColumn(Long fileId, Long userId, String name);
    int getProgress(Long fileId, Long userId);
    void saveProgress(Long fileId, Long userId, int lastRowIndex);
}
