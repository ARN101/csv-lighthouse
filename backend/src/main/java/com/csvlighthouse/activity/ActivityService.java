package com.csvlighthouse.activity;

import com.csvlighthouse.activity.dto.ActivityDto;
import java.util.List;

public interface ActivityService {
    void record(ActivityEvent event);
    List<ActivityDto> list(Long workspaceId, Long userId, int page, int size);
}
