package com.csvlighthouse.lead;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Inserts rows in JDBC batches of 500 (much faster than saving entities one by one). */
@Component
public class JdbcLeadRowBatchInserter implements LeadRowBatchInserter {

    static final int BATCH_SIZE = 500;
    static final int POSITION_GAP = 1024;
    private static final String SQL = "insert into lead_row (file_id, position, data, visited, version, updated_by, updated_at, deleted) "
            + "values (?, ?, cast(? as jsonb), false, 0, ?, now(), false)";

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public JdbcLeadRowBatchInserter(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @Override
    public void insertAll(Long fileId, List<Map<String, String>> rows, Long userId) {
        List<Object[]> batch = new ArrayList<>(BATCH_SIZE);
        for (int i = 0; i < rows.size(); i++) {
            batch.add(new Object[]{fileId, (i + 1) * POSITION_GAP, toJson(rows.get(i)), userId});
            if (batch.size() == BATCH_SIZE) {
                jdbc.batchUpdate(SQL, batch);
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            jdbc.batchUpdate(SQL, batch);
        }
    }

    private String toJson(Map<String, String> row) {
        try {
            return mapper.writeValueAsString(row);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
