package com.csvlighthouse.web;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.csvlighthouse.cleaning.CleaningController;
import com.csvlighthouse.cleaning.CleaningService;
import com.csvlighthouse.cleaning.DuplicateKey;
import com.csvlighthouse.cleaning.dto.CleanResultDto;
import com.csvlighthouse.cleaning.dto.DuplicateGroupDto;
import com.csvlighthouse.cleaning.dto.DuplicateScanDto;
import com.csvlighthouse.common.GlobalExceptionHandler;
import com.csvlighthouse.common.exceptions.ConflictException;
import com.csvlighthouse.config.SecurityConfig;
import com.csvlighthouse.export.ExportMode;
import com.csvlighthouse.export.ExportResult;
import com.csvlighthouse.export.ExportService;
import com.csvlighthouse.file.CsvFileController;
import com.csvlighthouse.file.CsvFileService;
import com.csvlighthouse.file.dto.CsvFileDto;
import com.csvlighthouse.lead.LeadRowController;
import com.csvlighthouse.lead.LeadRowService;
import com.csvlighthouse.lead.dto.BulkAction;
import com.csvlighthouse.lead.dto.BulkRequest;
import com.csvlighthouse.lead.dto.BulkResultDto;
import com.csvlighthouse.lead.dto.ChangesDto;
import com.csvlighthouse.lead.dto.RowDto;
import com.csvlighthouse.security.CurrentUser;
import com.csvlighthouse.security.JwtAuthFilter;
import com.csvlighthouse.security.JwtService;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {CsvFileController.class, LeadRowController.class, CleaningController.class})
@Import({SecurityConfig.class, JwtAuthFilter.class, CurrentUser.class, GlobalExceptionHandler.class})
class FileAndRowControllerTest {

    @Autowired private MockMvc mvc;

    @MockBean private JwtService jwtService;
    @MockBean private CsvFileService fileService;
    @MockBean private ExportService exportService;
    @MockBean private LeadRowService rowService;
    @MockBean private CleaningService cleaningService;

    private static final String AUTH = "Bearer valid-token";
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @BeforeEach
    void setUp() {
        when(jwtService.parseUserId("valid-token")).thenReturn(Optional.of(10L));
    }

    private CsvFileDto sampleFileDto(List<String> cols) {
        return new CsvFileDto(5L, 1L, "leads.csv", cols, Map.of(), 2, 10L, "Nihad", NOW, NOW);
    }

    private RowDto sampleRowDto(Long id, int version) {
        return new RowDto(id, 1024, Map.of("Company", "Acme", "Email", "a@acme.test"),
                "HOT", true, version, 10L, "Nihad", NOW, false);
    }

    @Test
    void unauthenticatedRequestsReturn401() throws Exception {
        mvc.perform(get("/api/workspaces/1/files"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void fileLifecycle_uploadListGetUpdateAndDelete() throws Exception {
        MockMultipartFile upload = new MockMultipartFile(
                "file", "leads.csv", "text/csv", "Company\nAcme\n".getBytes(StandardCharsets.UTF_8));
        CsvFileDto dto = sampleFileDto(List.of("Company"));
        when(fileService.upload(eq(1L), eq(10L), any())).thenReturn(dto);
        when(fileService.list(1L, 10L)).thenReturn(List.of(dto));
        when(fileService.get(5L, 10L)).thenReturn(dto);
        when(fileService.update(eq(5L), eq(10L), any())).thenReturn(
                new CsvFileDto(5L, 1L, "renamed.csv", List.of("Company"), Map.of("wrap", true), 2, 10L, "Nihad", NOW, NOW));

        mvc.perform(multipart("/api/workspaces/1/files").file(upload).header("Authorization", AUTH))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.fileName").value("leads.csv"));

        mvc.perform(get("/api/workspaces/1/files").header("Authorization", AUTH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(5));

        mvc.perform(get("/api/files/5").header("Authorization", AUTH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileName").value("leads.csv"));

        mvc.perform(patch("/api/files/5")
                        .header("Authorization", AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fileName\":\"renamed.csv\",\"settings\":{\"wrap\":true}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileName").value("renamed.csv"))
                .andExpect(jsonPath("$.settings.wrap").value(true));

        mvc.perform(delete("/api/files/5").header("Authorization", AUTH))
                .andExpect(status().isNoContent());
        verify(fileService).delete(5L, 10L);
    }

    @Test
    void columnsAndProgressAndExportDownload() throws Exception {
        when(fileService.addColumn(5L, 10L, "Website", "Company"))
                .thenReturn(sampleFileDto(List.of("Company", "Website", "Email")));
        when(fileService.deleteColumn(5L, 10L, "Email"))
                .thenReturn(sampleFileDto(List.of("Company", "Website")));
        when(fileService.getProgress(5L, 10L)).thenReturn(42);
        when(exportService.export(5L, 10L, ExportMode.ALL, Set.of(), null))
                .thenReturn(new ExportResult("leads-all.csv", "\uFEFFCompany\nAcme\n".getBytes(StandardCharsets.UTF_8)));

        mvc.perform(post("/api/files/5/columns")
                        .header("Authorization", AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Website\",\"afterColumn\":\"Company\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.columns[1]").value("Website"));

        mvc.perform(delete("/api/files/5/columns/Email").header("Authorization", AUTH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.columns.length()").value(2));

        mvc.perform(get("/api/files/5/progress").header("Authorization", AUTH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastRowIndex").value(42));

        mvc.perform(put("/api/files/5/progress")
                        .header("Authorization", AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lastRowIndex\":55}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastRowIndex").value(55));
        verify(fileService).saveProgress(5L, 10L, 55);

        mvc.perform(get("/api/files/5/export").param("mode", "ALL").header("Authorization", AUTH))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("leads-all.csv")))
                .andExpect(content().contentType("text/csv;charset=UTF-8"))
                .andExpect(content().string(containsString("Acme")));
    }

    @Test
    void rows_crudChangesSinceConflict409AndBulkActions() throws Exception {
        RowDto row1 = sampleRowDto(1L, 1);
        when(rowService.list(5L, 10L)).thenReturn(List.of(row1));
        when(rowService.create(eq(5L), eq(10L), any())).thenReturn(sampleRowDto(2L, 0));
        when(rowService.changes(5L, 10L, NOW))
                .thenReturn(new ChangesDto(NOW, List.of("Company"), Map.of(), List.of(row1), List.of(9L)));
        when(rowService.update(eq(1L), eq(10L), any()))
                .thenReturn(sampleRowDto(1L, 2))
                .thenThrow(new ConflictException("Row was changed by someone else", sampleRowDto(1L, 3)));
        when(rowService.bulk(5L, 10L, new BulkRequest(List.of(1L, 2L), BulkAction.MARK_VISITED, null)))
                .thenReturn(new BulkResultDto(2));

        mvc.perform(get("/api/files/5/rows").header("Authorization", AUTH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1));

        mvc.perform(post("/api/files/5/rows")
                        .header("Authorization", AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"afterRowId\":1,\"data\":{\"Company\":\"Beta\"}}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(2));

        mvc.perform(get("/api/files/5/rows/changes")
                        .param("since", "2026-01-01T00:00:00Z")
                        .header("Authorization", AUTH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows[0].id").value(1))
                .andExpect(jsonPath("$.deletedIds[0]").value(9));

        mvc.perform(patch("/api/rows/1")
                        .header("Authorization", AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":1,\"status\":\"HOT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2));

        mvc.perform(patch("/api/rows/1")
                        .header("Authorization", AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":1,\"status\":\"DISQUALIFIED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.current.version").value(3));

        mvc.perform(post("/api/files/5/rows/bulk")
                        .header("Authorization", AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rowIds\":[1,2],\"action\":\"MARK_VISITED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.affected").value(2));
    }

    @Test
    void cleaningEndpoints_delegateToCleaningService() throws Exception {
        when(cleaningService.scanDuplicates(5L, 10L, DuplicateKey.DOMAIN))
                .thenReturn(new DuplicateScanDto(List.of(new DuplicateGroupDto("acme.test", List.of(1L, 2L))), 1));
        when(cleaningService.purgeDuplicates(5L, 10L, DuplicateKey.DOMAIN)).thenReturn(new CleanResultDto(1));
        when(cleaningService.stripTracking(5L, 10L)).thenReturn(new CleanResultDto(3));
        when(cleaningService.extractDomain(eq(5L), eq(10L), any())).thenReturn(new CleanResultDto(4));
        when(cleaningService.findReplace(eq(5L), eq(10L), any())).thenReturn(new CleanResultDto(5));

        mvc.perform(post("/api/files/5/clean/duplicates/scan")
                        .header("Authorization", AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"key\":\"DOMAIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.removable").value(1));

        mvc.perform(post("/api/files/5/clean/duplicates/purge")
                        .header("Authorization", AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"key\":\"DOMAIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.affected").value(1));

        mvc.perform(post("/api/files/5/clean/strip-tracking").header("Authorization", AUTH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.affected").value(3));

        mvc.perform(post("/api/files/5/clean/extract-domain")
                        .header("Authorization", AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceColumn\":\"Website\",\"targetColumn\":\"Domain\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.affected").value(4));

        mvc.perform(post("/api/files/5/clean/find-replace")
                        .header("Authorization", AUTH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"find\":\"LLC\",\"replace\":\"Inc\",\"column\":\"Company\",\"caseSensitive\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.affected").value(5));
    }
}
