package com.csvlighthouse.common;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class AppMetrics {

    private final MeterRegistry registry;

    public AppMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void fileUploaded(int rows) {
        registry.counter("csvlighthouse_files_uploaded_total").increment();
        registry.counter("csvlighthouse_rows_imported_total").increment(rows);
    }

    public void statusChanged(String status, int count) {
        registry.counter("csvlighthouse_lead_status_changes_total", "status", status).increment(count);
    }

    public void cleanup(String type) {
        registry.counter("csvlighthouse_cleanup_operations_total", "type", type).increment();
    }

    public void rowConflict() {
        registry.counter("csvlighthouse_row_conflicts_total").increment();
    }
}
