package com.csvlighthouse.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.csvlighthouse.auth.entity.AppUser;
import com.csvlighthouse.file.entity.CsvFile;
import com.csvlighthouse.lead.entity.LeadRow;
import com.csvlighthouse.lead.entity.LeadStatus;
import com.csvlighthouse.lead.repository.LeadRowRepository;
import com.csvlighthouse.workspace.entity.Workspace;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class LeadRowRepositoryTest extends PostgresTestBase {

    @Autowired private LeadRowRepository rows;
    @Autowired private EntityManager em;

    private Long userId;
    private Long fileId;

    @BeforeEach
    void setUp() {
        AppUser user = new AppUser("Nihad", "nihad-" + System.nanoTime() + "@test.local", "hash");
        em.persist(user);
        em.flush();
        userId = user.getId();

        Workspace ws = new Workspace("Team", "INV" + (System.nanoTime() % 1_000_000), userId);
        em.persist(ws);
        em.flush();

        CsvFile file = new CsvFile(ws.getId(), "leads.csv", List.of("Company", "Website", "Notes"), userId);
        em.persist(file);
        em.flush();
        fileId = file.getId();
    }

    @Test
    void jsonbDataRoundTripsWithUnicodeAndSpecialCharacters() {
        LeadRow row = new LeadRow(fileId, 1024, Map.of(
                "Company", "Acme \"Co\" — Dhaka",
                "Website", "https://acme.test/?a=1&b=2",
                "Notes", "UTF-8 ✓"
        ), userId);
        row.setStatus(LeadStatus.HOT);
        row.setVisited(true);

        LeadRow saved = rows.saveAndFlush(row);
        em.clear();

        LeadRow reloaded = rows.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getData())
                .containsEntry("Company", "Acme \"Co\" — Dhaka")
                .containsEntry("Website", "https://acme.test/?a=1&b=2")
                .containsEntry("Notes", "UTF-8 ✓");
        assertThat(reloaded.getStatus()).isEqualTo(LeadStatus.HOT);
        assertThat(reloaded.isVisited()).isTrue();
        assertThat(reloaded.getPosition()).isEqualTo(1024);
    }

    @Test
    void updatedAtDeltaQueryReturnsActiveAndDeletedRowsAfterSince() throws InterruptedException {
        LeadRow oldRow = rows.saveAndFlush(new LeadRow(fileId, 1024, Map.of("Company", "Old"), userId));
        Thread.sleep(20);
        Instant since = Instant.now();
        Thread.sleep(20);

        LeadRow updatedRow = rows.saveAndFlush(new LeadRow(fileId, 2048, Map.of("Company", "Updated"), userId));
        LeadRow deletedRow = new LeadRow(fileId, 3072, Map.of("Company", "Deleted"), userId);
        deletedRow.setDeleted(true);
        deletedRow.touch(userId);
        rows.saveAndFlush(deletedRow);
        em.clear();

        List<LeadRow> delta = rows.findByFileIdAndUpdatedAtAfterOrderByPositionAsc(fileId, since);

        assertThat(delta).extracting(LeadRow::getId)
                .doesNotContain(oldRow.getId())
                .containsExactly(updatedRow.getId(), deletedRow.getId());
        assertThat(delta.get(1).isDeleted()).isTrue();
    }

    @Test
    void optimisticLockingRejectsStaleVersionUpdate() {
        LeadRow initial = rows.saveAndFlush(new LeadRow(fileId, 1024, Map.of("Company", "Initial"), userId));
        em.detach(initial);

        LeadRow fresh = rows.findById(initial.getId()).orElseThrow();
        fresh.setData(Map.of("Company", "Updated First"));
        fresh.touch(userId);
        rows.saveAndFlush(fresh);
        em.clear();

        initial.setData(Map.of("Company", "Stale Write"));
        assertThatThrownBy(() -> rows.saveAndFlush(initial))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }
}
