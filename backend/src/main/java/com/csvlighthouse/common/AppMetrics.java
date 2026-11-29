package com.csvlighthouse.common;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/** One small place for all our custom Micrometer metrics (they show up in Prometheus and Grafana). */
@Component
public class AppMetrics {

    private final MeterRegistry registry;
    private final Timer parseTimer;

    public AppMetrics(MeterRegistry registry) {
        this.registry = registry;
        this.parseTimer = Timer.builder("csvlighthouse_csv_parse_seconds")
                .description("Time spent parsing uploaded CSV files").register(registry);
    }

    public void fileUploaded(int rows) {
        registry.counter("csvlighthouse_files_uploaded_total").increment();
        registry.counter("csvlighthouse_rows_imported_total").increment(rows);
    }

    public void statusChanged(String status, int count) {
        registry.counter("csvlighthouse_lead_status_changes_total", "status", status).increment(count);
    }

    public void activity(String action) {
        registry.counter("csvlighthouse_activity_events_total", "action", action).increment();
    }

    public <T> T timeParse(Supplier<T> work) {
        return parseTimer.record(work);
    }
}
