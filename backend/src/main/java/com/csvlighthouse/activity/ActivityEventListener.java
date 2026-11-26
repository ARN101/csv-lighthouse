package com.csvlighthouse.activity;

import com.csvlighthouse.common.AppMetrics;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Observer pattern: listens for ActivityEvent, saves it to activity_log and counts it. */
@Component
public class ActivityEventListener {

    private final ActivityService activityService;
    private final AppMetrics metrics;

    public ActivityEventListener(ActivityService activityService, AppMetrics metrics) {
        this.activityService = activityService;
        this.metrics = metrics;
    }

    @EventListener
    public void on(ActivityEvent event) {
        activityService.record(event);
        metrics.activity(event.getAction());
    }
}
