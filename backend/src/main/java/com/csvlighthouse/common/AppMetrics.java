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
}
