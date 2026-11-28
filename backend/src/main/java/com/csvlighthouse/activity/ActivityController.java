package com.csvlighthouse.activity;

import com.csvlighthouse.activity.dto.ActivityDto;
import com.csvlighthouse.security.CurrentUser;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
public class ActivityController {

    private final ActivityService activityService;
    private final CurrentUser currentUser;

    public ActivityController(ActivityService activityService, CurrentUser currentUser) {
        this.activityService = activityService;
        this.currentUser = currentUser;
    }

    @GetMapping("/api/workspaces/{id}/activity")
    public List<ActivityDto> feed(@PathVariable Long id,
                                  @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "20") int size) {
        return activityService.list(id, currentUser.id(), page, size);
    }
}
