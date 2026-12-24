package com.krikbuzz;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.krikbuzz.history.HistoryRepository;
import com.krikbuzz.match.MatchSummary;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** Uses its own database, so removing matches cannot disturb other tests. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:prune;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
class PruneTest {
    @Autowired HistoryRepository repo;

    private static MatchSummary match(int day) {
        String date = java.time.LocalDate.of(2026, 1, 1).plusDays(day) + "T10:00:00Z";
        return new MatchSummary("p" + day, false, "Finished", "", "T20", 20, date,
                new MatchSummary.Team(1, "A", "A"), new MatchSummary.Team(2, "B", "B"), List.of());
    }

    @Test
    void fiftiethMatchRemovesTheOldestTen() {
        for (int i = 1; i <= 49; i++) repo.save(match(i), List.of());
        assertEquals(0, repo.prune(50, 10));
        repo.save(match(50), List.of());
        assertEquals(10, repo.prune(50, 10));
        assertEquals(40, repo.count(""));
        assertFalse(repo.exists("p10"));
        assertTrue(repo.exists("p11"));
        assertTrue(repo.tooOld(match(5)));
        assertFalse(repo.tooOld(match(60)));
    }
}
