package com.csvlighthouse.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.DockerClientFactory;

/**
 * The whole story against a real PostgreSQL:
 * register -> login -> create workspace -> join -> upload CSV -> edit row -> conflict -> clean -> export.
 */
@EnabledIf(value = "dockerAvailable", disabledReason = "Docker is not available")
@SpringBootTest
@AutoConfigureMockMvc
@org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability
class FullFlowIntegrationTest extends PostgresTestBase {

    private static final String CSV = "Company,Website,Email\n"
            + "Acme,https://www.acme.com/?utm_source=x,hi@acme.com\n"
            + "Acme Again,http://acme.com,sales@acme.com\n"
            + "Beta,beta.io,hello@beta.io\n";

    @Autowired MockMvc mvc;

    static boolean dockerAvailable() {
        return DockerClientFactory.instance().isDockerAvailable();
    }

    private String json(ResultActions r) throws Exception {
        return r.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String register(String name) throws Exception {
        String email = name.toLowerCase() + UUID.randomUUID().toString().substring(0, 6) + "@test.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + name + "\",\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated());
        String body = json(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}")).andExpect(status().isOk()));
        return "Bearer " + JsonPath.read(body, "$.token");
    }

    @Test
    void teamWorkflow_endToEnd_worksAndProtectsData() throws Exception {
        String ann = register("Ann");
        String bob = register("Bob");
        String eve = register("Eve");

        // workspace + invite code
        String ws = json(mvc.perform(post("/api/workspaces").header("Authorization", ann)
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Sales Team\"}")).andExpect(status().isCreated()));
        int wsId = JsonPath.read(ws, "$.id");
        String code = JsonPath.read(ws, "$.inviteCode");
        mvc.perform(post("/api/workspaces/join").header("Authorization", bob).contentType(MediaType.APPLICATION_JSON)
                .content("{\"inviteCode\":\"" + code + "\"}")).andExpect(status().isOk());

        // upload
        MockMultipartFile file = new MockMultipartFile("file", "leads.csv", "text/csv", CSV.getBytes(StandardCharsets.UTF_8));
        String uploaded = json(mvc.perform(multipart("/api/workspaces/" + wsId + "/files").file(file)
                .header("Authorization", ann)).andExpect(status().isCreated()));
        int fileId = JsonPath.read(uploaded, "$.id");
        assertThat((Integer) JsonPath.read(uploaded, "$.rowCount")).isEqualTo(3);

        // non-member is blocked everywhere
        mvc.perform(get("/api/files/" + fileId + "/rows").header("Authorization", eve)).andExpect(status().isForbidden());
        mvc.perform(get("/api/workspaces/" + wsId).header("Authorization", eve)).andExpect(status().isForbidden());
        mvc.perform(get("/api/files/" + fileId + "/rows")).andExpect(status().isUnauthorized());

        // both members read rows
        String rows = json(mvc.perform(get("/api/files/" + fileId + "/rows").header("Authorization", bob)).andExpect(status().isOk()));
        int rowId = JsonPath.read(rows, "$[0].id");
        assertThat((String) JsonPath.read(rows, "$[0].data.Company")).isEqualTo("Acme");

        // Bob edits row at version 0 -> ok
        String edited = json(mvc.perform(patch("/api/rows/" + rowId).header("Authorization", bob)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":0,\"data\":{\"Company\":\"Acme Corp\"},\"status\":\"HOT\"}")).andExpect(status().isOk()));
        assertThat((Integer) JsonPath.read(edited, "$.version")).isEqualTo(1);
        assertThat((String) JsonPath.read(edited, "$.updatedByName")).isEqualTo("Bob");

        // Ann edits the same row, still at version 0 -> 409 with Bob's copy
        String conflict = json(mvc.perform(patch("/api/rows/" + rowId).header("Authorization", ann)
                .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0,\"data\":{\"Company\":\"Mine\"}}"))
                .andExpect(status().isConflict()));
        assertThat((String) JsonPath.read(conflict, "$.current.data.Company")).isEqualTo("Acme Corp");

        // polling returns the changed row
        String changes = json(mvc.perform(get("/api/files/" + fileId + "/rows/changes?since=2000-01-01T00:00:00Z")
                .header("Authorization", ann)).andExpect(status().isOk()));
        assertThat((Integer) JsonPath.read(changes, "$.rows.length()")).isEqualTo(3);

        // cleaning: strip tracking, purge duplicate domains
        String stripped = json(mvc.perform(post("/api/files/" + fileId + "/clean/strip-tracking")
                .header("Authorization", ann)).andExpect(status().isOk()));
        assertThat((Integer) JsonPath.read(stripped, "$.affected")).isEqualTo(1);
        String purged = json(mvc.perform(post("/api/files/" + fileId + "/clean/duplicates/purge")
                .header("Authorization", ann).contentType(MediaType.APPLICATION_JSON).content("{\"key\":\"DOMAIN\"}"))
                .andExpect(status().isOk()));
        assertThat((Integer) JsonPath.read(purged, "$.affected")).isEqualTo(1);

        // pollers learn about the deletion
        String after = json(mvc.perform(get("/api/files/" + fileId + "/rows/changes?since=2000-01-01T00:00:00Z")
                .header("Authorization", bob)).andExpect(status().isOk()));
        assertThat((Integer) JsonPath.read(after, "$.deletedIds.length()")).isEqualTo(1);

        // add a column through the API and extract domains into it
        mvc.perform(post("/api/files/" + fileId + "/clean/extract-domain").header("Authorization", ann)
                .contentType(MediaType.APPLICATION_JSON).content("{\"sourceColumn\":\"Website\"}")).andExpect(status().isOk());

        // export
        String csv = json(mvc.perform(get("/api/files/" + fileId + "/export?mode=ALL").header("Authorization", bob))
                .andExpect(status().isOk()));
        assertThat(csv).startsWith("\uFEFFCompany,Website,Email,Clean Domain,Lead Status,Visited");
        assertThat(csv).contains("Acme Corp").contains("acme.com,acme.com").doesNotContain("utm_source").doesNotContain("Acme Again");

        // activity feed + metrics
        String feed = json(mvc.perform(get("/api/workspaces/" + wsId + "/activity").header("Authorization", ann))
                .andExpect(status().isOk()));
        assertThat(feed).contains("FILE_UPLOADED").contains("DUPLICATES_PURGED").contains("ROW_STATUS_CHANGED");
        String metrics = json(mvc.perform(get("/actuator/prometheus")).andExpect(status().isOk()));
        assertThat(metrics).contains("csvlighthouse_files_uploaded_total").contains("csvlighthouse_row_conflicts_total");

        // only the owner/uploader can delete the file; bob (not uploader, not owner) cannot
        mvc.perform(delete("/api/files/" + fileId).header("Authorization", bob)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/files/" + fileId).header("Authorization", ann)).andExpect(status().isNoContent());
    }

    @Test
    void upload_badFiles_areRejected() throws Exception {
        String ann = register("Ann");
        String ws = json(mvc.perform(post("/api/workspaces").header("Authorization", ann)
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"W\"}")));
        int wsId = JsonPath.read(ws, "$.id");
        mvc.perform(multipart("/api/workspaces/" + wsId + "/files")
                .file(new MockMultipartFile("file", "notes.txt", "text/plain", "x".getBytes()))
                .header("Authorization", ann)).andExpect(status().isBadRequest());
        byte[] big = new byte[11 * 1024 * 1024];
        java.util.Arrays.fill(big, (byte) 'a');
        mvc.perform(multipart("/api/workspaces/" + wsId + "/files")
                .file(new MockMultipartFile("file", "big.csv", "text/csv", big))
                .header("Authorization", ann)).andExpect(status().isPayloadTooLarge());
    }
}
