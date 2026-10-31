package game.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** 校验 ClueManager 的获得、查询、只读快照与原子恢复行为。 */
class ClueManagerTest {

    @Test
    void firstAcquisitionIsReportedAndRecorded() {
        ClueManager clues = new ClueManager();

        assertEquals(ClueAcquisitionResult.FIRST_ACQUIRED, clues.acquire("C01"));
        assertTrue(clues.hasClue("C01"));
        assertEquals(1, clues.getClueCount());
    }

    @Test
    void duplicateAcquisitionIsReportedWithoutCountingTwice() {
        ClueManager clues = new ClueManager();

        assertEquals(ClueAcquisitionResult.FIRST_ACQUIRED, clues.acquire("C01"));
        assertEquals(ClueAcquisitionResult.ALREADY_ACQUIRED, clues.acquire("C01"));

        assertEquals(1, clues.getClueCount());
        assertEquals(Set.of("C01"), clues.getClues());
    }

    @Test
    void acquiresMultipleDistinctClues() {
        ClueManager clues = new ClueManager();

        assertEquals(ClueAcquisitionResult.FIRST_ACQUIRED, clues.acquire("C01"));
        assertEquals(ClueAcquisitionResult.FIRST_ACQUIRED, clues.acquire("C02"));

        assertEquals(2, clues.getClueCount());
        assertTrue(clues.hasClue("C01"));
        assertTrue(clues.hasClue("C02"));
        assertEquals(Set.of("C01", "C02"), clues.getClues());
    }

    @Test
    void queriesAcquiredAndNotAcquiredClues() {
        ClueManager clues = new ClueManager();
        clues.acquire("C01");

        assertTrue(clues.hasClue("C01"));
        assertFalse(clues.hasClue("C02"));
        assertEquals(1, clues.getClueCount());
    }

    @Test
    void returnedSetCannotModifyInternalStateAndIsASnapshot() {
        ClueManager clues = new ClueManager();
        clues.acquire("C01");

        Set<String> snapshot = clues.getClues();

        assertThrows(UnsupportedOperationException.class, () -> snapshot.add("C02"));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.remove("C01"));
        assertThrows(UnsupportedOperationException.class, snapshot::clear);

        assertEquals(1, clues.getClueCount());
        assertTrue(clues.hasClue("C01"));

        clues.acquire("C02");
        assertFalse(snapshot.contains("C02"));
        assertEquals(2, clues.getClueCount());
    }

    @Test
    void restoresStateFromCollectionAndReplacesPreviousState() {
        ClueManager clues = new ClueManager();
        clues.acquire("C99");

        clues.restore(List.of("C01", "C02"));

        assertEquals(2, clues.getClueCount());
        assertTrue(clues.hasClue("C01"));
        assertTrue(clues.hasClue("C02"));
        assertFalse(clues.hasClue("C99"));
        assertEquals(Set.of("C01", "C02"), clues.getClues());
    }

    @Test
    void restoredCluesAreNotDuplicatedOnAcquire() {
        ClueManager clues = new ClueManager();
        clues.restore(List.of("C01", "C02"));

        assertEquals(ClueAcquisitionResult.ALREADY_ACQUIRED, clues.acquire("C01"));
        assertEquals(2, clues.getClueCount());
    }

    @Test
    void restoreDeduplicatesRepeatedIds() {
        ClueManager clues = new ClueManager();

        clues.restore(List.of("C01", "C01", "C02"));

        assertEquals(2, clues.getClueCount());
        assertEquals(Set.of("C01", "C02"), clues.getClues());
    }

    @Test
    void restoreEmptyCollectionClearsState() {
        ClueManager clues = new ClueManager();
        clues.acquire("C01");

        clues.restore(List.of());

        assertEquals(0, clues.getClueCount());
        assertFalse(clues.hasClue("C01"));
        assertTrue(clues.getClues().isEmpty());
    }

    @Test
    void rejectsEmptyBlankAndNullIdsWithoutChangingState() {
        ClueManager clues = new ClueManager();
        clues.acquire("C01");

        assertThrows(IllegalArgumentException.class, () -> clues.acquire(""));
        assertThrows(IllegalArgumentException.class, () -> clues.acquire("   "));
        assertThrows(IllegalArgumentException.class, () -> clues.acquire(null));
        assertThrows(IllegalArgumentException.class, () -> clues.hasClue(""));
        assertThrows(IllegalArgumentException.class, () -> clues.hasClue("   "));
        assertThrows(IllegalArgumentException.class, () -> clues.hasClue(null));

        assertEquals(1, clues.getClueCount());
        assertTrue(clues.hasClue("C01"));
    }

    @Test
    void rejectsNullRestoreCollection() {
        ClueManager clues = new ClueManager();

        assertThrows(IllegalArgumentException.class, () -> clues.restore(null));
    }

    @Test
    void invalidRestoreDoesNotPartiallyUpdateState() {
        ClueManager clues = new ClueManager();
        clues.acquire("C01");

        assertThrows(IllegalArgumentException.class,
                () -> clues.restore(List.of("C02", "   ")));

        assertEquals(1, clues.getClueCount());
        assertTrue(clues.hasClue("C01"));
        assertFalse(clues.hasClue("C02"));
    }

    @Test
    void nullElementInRestoreDoesNotPartiallyUpdateState() {
        ClueManager clues = new ClueManager();
        clues.acquire("C01");

        assertThrows(IllegalArgumentException.class,
                () -> clues.restore(Arrays.asList("C02", null)));

        assertEquals(1, clues.getClueCount());
        assertTrue(clues.hasClue("C01"));
        assertFalse(clues.hasClue("C02"));
    }

    @Test
    void trimsSurroundingWhitespaceWhenNormalizingIds() {
        ClueManager clues = new ClueManager();

        assertEquals(ClueAcquisitionResult.FIRST_ACQUIRED, clues.acquire("  C01  "));

        assertEquals(1, clues.getClueCount());
        assertTrue(clues.hasClue("C01"));
        assertEquals(ClueAcquisitionResult.ALREADY_ACQUIRED, clues.acquire("C01"));
    }

    @Test
    void acceptsIdsThatWereNotPreRegisteredOrFormattedAsCxx() {
        ClueManager clues = new ClueManager();

        assertEquals(ClueAcquisitionResult.FIRST_ACQUIRED, clues.acquire("FUTURE_CLUE_99"));

        assertTrue(clues.hasClue("FUTURE_CLUE_99"));
        assertEquals(1, clues.getClueCount());
    }
}
