package game.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** 校验 StoryState 的初始值、范围、flags、四态线索、快照与原子恢复。 */
class StoryStateTest {

    @Test
    void newGameUsesDocumentedInitialValues() {
        StoryState state = StoryState.newGame();

        assertEquals(12, state.getTimeRemaining());
        assertEquals(0, state.getRiskLevel());
        assertEquals(0, state.getEnemyAlert());
        assertEquals(0, state.getNpcTrustMare());
        assertEquals(100, state.getSealIntegrity());
        assertEquals(ConflictResolution.UNDECIDED, state.getConflictResolution());
        assertTrue(state.getFlags().isEmpty());
        assertTrue(state.getPreparedFlags().isEmpty());
        assertEquals(0, state.getClueCount());
    }

    @Test
    void numericStatesAcceptDocumentedBoundaries() {
        StoryState state = StoryState.newGame();

        state.setTimeRemaining(0);
        assertEquals(0, state.getTimeRemaining());
        state.setTimeRemaining(12);
        assertEquals(12, state.getTimeRemaining());

        state.setRiskLevel(0);
        state.setRiskLevel(3);
        assertEquals(3, state.getRiskLevel());

        state.setEnemyAlert(0);
        state.setEnemyAlert(3);
        assertEquals(3, state.getEnemyAlert());

        state.setNpcTrustMare(0);
        state.setNpcTrustMare(3);
        assertEquals(3, state.getNpcTrustMare());

        state.setSealIntegrity(0);
        state.setSealIntegrity(100);
        assertEquals(100, state.getSealIntegrity());
    }

    @Test
    void invalidNumericValuesAreRejectedWithoutChangingState() {
        StoryState state = StoryState.newGame();
        state.setTimeRemaining(7);
        state.setRiskLevel(2);
        state.setEnemyAlert(1);
        state.setNpcTrustMare(3);
        state.setSealIntegrity(55);

        assertThrows(IllegalArgumentException.class, () -> state.setTimeRemaining(-1));
        assertThrows(IllegalArgumentException.class, () -> state.setTimeRemaining(13));
        assertThrows(IllegalArgumentException.class, () -> state.setRiskLevel(-1));
        assertThrows(IllegalArgumentException.class, () -> state.setRiskLevel(4));
        assertThrows(IllegalArgumentException.class, () -> state.setEnemyAlert(-1));
        assertThrows(IllegalArgumentException.class, () -> state.setEnemyAlert(4));
        assertThrows(IllegalArgumentException.class, () -> state.setNpcTrustMare(-1));
        assertThrows(IllegalArgumentException.class, () -> state.setNpcTrustMare(4));
        assertThrows(IllegalArgumentException.class, () -> state.setSealIntegrity(-1));
        assertThrows(IllegalArgumentException.class, () -> state.setSealIntegrity(101));

        assertEquals(7, state.getTimeRemaining());
        assertEquals(2, state.getRiskLevel());
        assertEquals(1, state.getEnemyAlert());
        assertEquals(3, state.getNpcTrustMare());
        assertEquals(55, state.getSealIntegrity());
    }

    @Test
    void storyFlagsCanBeSetQueriedAndRepeated() {
        StoryState state = StoryState.newGame();

        assertFalse(state.isFlagSet(StoryFlag.TIME_ZERO_PROCESSED));
        state.setFlag(StoryFlag.TIME_ZERO_PROCESSED, true);
        assertTrue(state.isFlagSet(StoryFlag.TIME_ZERO_PROCESSED));
        state.setFlag(StoryFlag.TIME_ZERO_PROCESSED, true);
        assertTrue(state.isFlagSet(StoryFlag.TIME_ZERO_PROCESSED));

        state.setFlag(StoryFlag.PRESSURE_SYSTEM_UNDERSTOOD, true);
        assertTrue(state.isFlagSet(StoryFlag.PRESSURE_SYSTEM_UNDERSTOOD));
        assertFalse(state.isFlagSet(StoryFlag.BYPASS_CONFIRMED));
        assertFalse(state.isFlagSet(StoryFlag.MAINTENANCE_ROUTE_FOUND));

        state.setFlag(StoryFlag.TIME_ZERO_PROCESSED, false);
        state.setFlag(StoryFlag.TIME_ZERO_PROCESSED, false);
        assertFalse(state.isFlagSet(StoryFlag.TIME_ZERO_PROCESSED));
    }

    @Test
    void unknownStoryFlagIsRejected() {
        StoryState state = StoryState.newGame();

        assertEquals(StoryFlag.TIME_ZERO_PROCESSED, StoryFlag.fromId("time_zero_processed"));
        assertThrows(IllegalArgumentException.class, () -> StoryFlag.fromId("unknown_flag"));
        assertThrows(IllegalArgumentException.class, () -> StoryFlag.fromId("   "));
        assertThrows(IllegalArgumentException.class, () -> state.setFlag(null, true));
        assertThrows(IllegalArgumentException.class, () -> state.isFlagSet(null));
    }

    @Test
    void clueAcquisitionAndQueriesAreStable() {
        StoryState state = StoryState.newGame();

        assertEquals(ClueAcquisitionResult.FIRST_ACQUIRED, state.acquireClue(" C01 "));
        assertTrue(state.hasClue("C01"));
        assertEquals(1, state.getClueCount());
        assertEquals(Set.of("C01"), state.getClueIds());
        assertTrue(state.hasClueStatus("C01", ClueStatus.FOUND));
        assertFalse(state.hasClueStatus("C01", ClueStatus.UNDERSTOOD));
        assertFalse(state.hasClueStatus("C02", ClueStatus.FOUND));

        assertEquals(ClueAcquisitionResult.ALREADY_ACQUIRED, state.acquireClue("C01"));
        assertEquals(1, state.getClueCount());
    }

    @Test
    void unacquiredClueCannotReceiveOtherStatuses() {
        StoryState state = StoryState.newGame();

        assertThrows(IllegalArgumentException.class, () -> state.markClueUnderstood("C01"));
        assertThrows(IllegalArgumentException.class, () -> state.markClueVerified("C01"));
        assertThrows(IllegalArgumentException.class, () -> state.markClueUsed("C01"));

        assertEquals(0, state.getClueCount());
        assertFalse(state.hasClue("C01"));
    }

    @Test
    void clueStatusesAreIndependentAfterFound() {
        StoryState state = StoryState.newGame();
        state.acquireClue("C01");

        assertTrue(state.markClueUnderstood("C01"));
        assertTrue(state.hasClueStatus("C01", ClueStatus.UNDERSTOOD));
        assertFalse(state.hasClueStatus("C01", ClueStatus.VERIFIED));
        assertFalse(state.hasClueStatus("C01", ClueStatus.USED));

        assertTrue(state.markClueVerified("C01"));
        assertTrue(state.hasClueStatus("C01", ClueStatus.UNDERSTOOD));
        assertTrue(state.hasClueStatus("C01", ClueStatus.VERIFIED));
        assertFalse(state.hasClueStatus("C01", ClueStatus.USED));

        assertTrue(state.markClueUsed("C01"));
        assertTrue(state.hasClueStatus("C01", ClueStatus.FOUND));
        assertTrue(state.hasClueStatus("C01", ClueStatus.UNDERSTOOD));
        assertTrue(state.hasClueStatus("C01", ClueStatus.VERIFIED));
        assertTrue(state.hasClueStatus("C01", ClueStatus.USED));

        state.acquireClue("C02");
        assertTrue(state.markClueUsed("C02"));
        assertTrue(state.hasClueStatus("C02", ClueStatus.USED));
        assertFalse(state.hasClueStatus("C02", ClueStatus.UNDERSTOOD));
        assertFalse(state.hasClueStatus("C02", ClueStatus.VERIFIED));
    }

    @Test
    void repeatedClueStatusMarksAreStable() {
        StoryState state = StoryState.newGame();
        state.acquireClue("C01");

        assertTrue(state.markClueUnderstood("C01"));
        assertFalse(state.markClueUnderstood("C01"));
        assertTrue(state.hasClueStatus("C01", ClueStatus.UNDERSTOOD));
        assertEquals(1, state.getClueCount());
    }

    @Test
    void returnedCollectionsCannotModifyInternalState() {
        StoryState state = StoryState.newGame();
        state.acquireClue("C01");
        state.markClueUnderstood("C01");
        state.setFlag(StoryFlag.TIME_ZERO_PROCESSED, true);
        state.markPrepared(PreparedFlag.EVACUATION_STARTED);

        Set<StoryFlag> flags = state.getFlags();
        assertThrows(UnsupportedOperationException.class,
                () -> flags.add(StoryFlag.BYPASS_CONFIRMED));
        assertThrows(UnsupportedOperationException.class,
                () -> flags.remove(StoryFlag.TIME_ZERO_PROCESSED));
        assertThrows(UnsupportedOperationException.class, flags::clear);

        Set<PreparedFlag> prepared = state.getPreparedFlags();
        assertThrows(UnsupportedOperationException.class,
                () -> prepared.add(PreparedFlag.EVACUATION_STARTED));
        assertThrows(UnsupportedOperationException.class,
                () -> prepared.remove(PreparedFlag.EVACUATION_STARTED));
        assertThrows(UnsupportedOperationException.class, prepared::clear);

        Set<String> clueIds = state.getClueIds();
        assertThrows(UnsupportedOperationException.class, () -> clueIds.add("C02"));
        assertThrows(UnsupportedOperationException.class, () -> clueIds.remove("C01"));
        assertThrows(UnsupportedOperationException.class, clueIds::clear);

        Set<ClueStatus> statuses = state.getClueStatuses("C01");
        assertThrows(UnsupportedOperationException.class, () -> statuses.add(ClueStatus.USED));
        assertThrows(UnsupportedOperationException.class, () -> statuses.remove(ClueStatus.FOUND));
        assertThrows(UnsupportedOperationException.class, statuses::clear);

        Map<String, Set<ClueStatus>> clueStates = state.getClueStates();
        assertThrows(UnsupportedOperationException.class, () -> clueStates.put("C02", EnumSet.of(ClueStatus.FOUND)));
        assertThrows(UnsupportedOperationException.class, () -> clueStates.remove("C01"));
        assertThrows(UnsupportedOperationException.class, clueStates::clear);
        assertThrows(UnsupportedOperationException.class,
                () -> clueStates.get("C01").add(ClueStatus.USED));

        assertTrue(state.isFlagSet(StoryFlag.TIME_ZERO_PROCESSED));
        assertTrue(state.isPrepared(PreparedFlag.EVACUATION_STARTED));
        assertTrue(state.hasClue("C01"));
        assertTrue(state.hasClueStatus("C01", ClueStatus.UNDERSTOOD));
    }

    @Test
    void snapshotAndRestoreRoundTripRestoresAllFields() {
        StoryState original = StoryState.newGame();
        original.setTimeRemaining(8);
        original.setRiskLevel(2);
        original.setEnemyAlert(1);
        original.setNpcTrustMare(3);
        original.setSealIntegrity(55);
        original.setConflictResolution(ConflictResolution.BLOCKADE);
        original.setFlag(StoryFlag.TIME_ZERO_PROCESSED, true);
        original.setFlag(StoryFlag.PRESSURE_SYSTEM_UNDERSTOOD, true);
        original.markPrepared(PreparedFlag.EVACUATION_STARTED);
        original.acquireClue("C06");
        original.markClueUnderstood("C06");
        original.markClueVerified("C06");

        StoryState.Snapshot snapshot = original.snapshot();

        original.setTimeRemaining(0);
        original.setFlag(StoryFlag.TIME_ZERO_PROCESSED, false);
        original.acquireClue("C07");
        original.markClueUsed("C07");

        StoryState restored = StoryState.newGame();
        restored.restore(snapshot);

        assertEquals(8, restored.getTimeRemaining());
        assertEquals(2, restored.getRiskLevel());
        assertEquals(1, restored.getEnemyAlert());
        assertEquals(3, restored.getNpcTrustMare());
        assertEquals(55, restored.getSealIntegrity());
        assertEquals(ConflictResolution.BLOCKADE, restored.getConflictResolution());
        assertTrue(restored.isFlagSet(StoryFlag.TIME_ZERO_PROCESSED));
        assertTrue(restored.isFlagSet(StoryFlag.PRESSURE_SYSTEM_UNDERSTOOD));
        assertTrue(restored.isPrepared(PreparedFlag.EVACUATION_STARTED));
        assertEquals(1, restored.getClueCount());
        assertTrue(restored.hasClueStatus("C06", ClueStatus.FOUND));
        assertTrue(restored.hasClueStatus("C06", ClueStatus.UNDERSTOOD));
        assertTrue(restored.hasClueStatus("C06", ClueStatus.VERIFIED));
        assertFalse(restored.hasClue("C07"));

        // 快照是防御性拷贝，不受原对象后续修改影响。
        assertEquals(8, snapshot.getTimeRemaining());
        assertTrue(snapshot.getFlags().contains(StoryFlag.TIME_ZERO_PROCESSED));
        assertFalse(snapshot.getClueStates().containsKey("C07"));
    }

    @Test
    void nullSnapshotIsRejectedWithoutChangingState() {
        StoryState state = StoryState.newGame();
        state.setTimeRemaining(5);

        assertThrows(IllegalArgumentException.class, () -> state.restore(null));
        assertEquals(5, state.getTimeRemaining());
    }

    @Test
    void invalidNumericSnapshotDoesNotPartiallyUpdate() {
        StoryState state = StoryState.newGame();
        state.setTimeRemaining(9);
        state.acquireClue("C01");

        StoryState.Snapshot invalid = new StoryState.Snapshot(
                13, 0, 0, 0, 100,
                ConflictResolution.UNDECIDED,
                EnumSet.noneOf(StoryFlag.class),
                EnumSet.noneOf(PreparedFlag.class),
                Collections.emptyMap());

        assertThrows(IllegalArgumentException.class, () -> state.restore(invalid));
        assertEquals(9, state.getTimeRemaining());
        assertTrue(state.hasClue("C01"));
        assertEquals(1, state.getClueCount());
    }

    @Test
    void restoreRejectsClueStatusWithoutFound() {
        StoryState state = StoryState.newGame();
        state.acquireClue("C01");

        Map<String, Set<ClueStatus>> invalidClues = new LinkedHashMap<>();
        invalidClues.put("C02", EnumSet.of(ClueStatus.UNDERSTOOD));
        StoryState.Snapshot invalid = new StoryState.Snapshot(
                12, 0, 0, 0, 100,
                ConflictResolution.UNDECIDED,
                EnumSet.noneOf(StoryFlag.class),
                EnumSet.noneOf(PreparedFlag.class),
                invalidClues);

        assertThrows(IllegalArgumentException.class, () -> state.restore(invalid));
        assertTrue(state.hasClue("C01"));
        assertFalse(state.hasClue("C02"));
        assertEquals(1, state.getClueCount());
    }

    @Test
    void restoreRejectsBlankClueIdWithoutPartialUpdate() {
        StoryState state = StoryState.newGame();
        state.acquireClue("C01");

        Map<String, Set<ClueStatus>> invalidClues = new LinkedHashMap<>();
        invalidClues.put("   ", EnumSet.of(ClueStatus.FOUND));
        StoryState.Snapshot invalid = new StoryState.Snapshot(
                12, 0, 0, 0, 100,
                ConflictResolution.UNDECIDED,
                EnumSet.noneOf(StoryFlag.class),
                EnumSet.noneOf(PreparedFlag.class),
                invalidClues);

        assertThrows(IllegalArgumentException.class, () -> state.restore(invalid));
        assertTrue(state.hasClue("C01"));
        assertEquals(1, state.getClueCount());
    }

    @Test
    void restoreRejectsDuplicateNormalizedClueIds() {
        StoryState state = StoryState.newGame();
        state.acquireClue("C01");

        Map<String, Set<ClueStatus>> invalidClues = new LinkedHashMap<>();
        invalidClues.put("C02", EnumSet.of(ClueStatus.FOUND));
        invalidClues.put(" C02 ", EnumSet.of(ClueStatus.FOUND));
        StoryState.Snapshot invalid = new StoryState.Snapshot(
                12, 0, 0, 0, 100,
                ConflictResolution.UNDECIDED,
                EnumSet.noneOf(StoryFlag.class),
                EnumSet.noneOf(PreparedFlag.class),
                invalidClues);

        assertThrows(IllegalArgumentException.class, () -> state.restore(invalid));
        assertTrue(state.hasClue("C01"));
        assertFalse(state.hasClue("C02"));
    }

    @Test
    void clueStatusesAndStoryFlagsDoNotAutoModifyEachOther() {
        StoryState state = StoryState.newGame();
        state.acquireClue("C06");

        assertFalse(state.isFlagSet(StoryFlag.PRESSURE_SYSTEM_UNDERSTOOD));
        assertFalse(state.hasClueStatus("C06", ClueStatus.UNDERSTOOD));
        state.setFlag(StoryFlag.PRESSURE_SYSTEM_UNDERSTOOD, true);
        assertFalse(state.hasClueStatus("C06", ClueStatus.UNDERSTOOD));

        state.acquireClue("C07");
        assertFalse(state.isFlagSet(StoryFlag.BYPASS_CONFIRMED));
        state.setFlag(StoryFlag.BYPASS_CONFIRMED, true);
        assertFalse(state.hasClueStatus("C07", ClueStatus.UNDERSTOOD));

        state.acquireClue("C08");
        assertFalse(state.isFlagSet(StoryFlag.COUNTERWEIGHT_PREPARED));
        state.markClueUnderstood("C08");
        assertFalse(state.isFlagSet(StoryFlag.COUNTERWEIGHT_PREPARED));
        state.setFlag(StoryFlag.COUNTERWEIGHT_PREPARED, true);
        assertFalse(state.hasClueStatus("C08", ClueStatus.USED));
    }

    @Test
    void timeZeroFlagIsIndependentFromTimeValue() {
        StoryState state = StoryState.newGame();

        state.setTimeRemaining(0);
        assertFalse(state.isFlagSet(StoryFlag.TIME_ZERO_PROCESSED));
        state.setFlag(StoryFlag.TIME_ZERO_PROCESSED, true);
        assertEquals(0, state.getTimeRemaining());
        state.setTimeRemaining(12);
        assertTrue(state.isFlagSet(StoryFlag.TIME_ZERO_PROCESSED));
    }

    @Test
    void sealIntegrityHasNoBattleLocalField() {
        StoryState state = StoryState.newGame();
        assertEquals(100, state.getSealIntegrity());
        state.setSealIntegrity(40);
        assertEquals(40, state.getSealIntegrity());

        assertTrue(Arrays.stream(StoryState.class.getDeclaredFields())
                .noneMatch(field -> field.getName().toLowerCase().contains("battle")));
        assertTrue(Arrays.stream(StoryState.Snapshot.class.getDeclaredFields())
                .noneMatch(field -> field.getName().toLowerCase().contains("battle")));
    }

    @Test
    void conflictResolutionCanBeSetRestoredAndRejectsNull() {
        StoryState state = StoryState.newGame();
        state.setConflictResolution(ConflictResolution.RECONSTRUCTION);
        StoryState.Snapshot snapshot = state.snapshot();

        StoryState restored = StoryState.newGame();
        restored.restore(snapshot);
        assertEquals(ConflictResolution.RECONSTRUCTION, restored.getConflictResolution());

        assertThrows(IllegalArgumentException.class,
                () -> state.setConflictResolution(null));
        assertEquals(ConflictResolution.RECONSTRUCTION, state.getConflictResolution());
    }

    @Test
    void preparedFlagLifecycleIsStableAndRestorable() {
        StoryState state = StoryState.newGame();
        assertFalse(state.isPrepared(PreparedFlag.EVACUATION_STARTED));
        assertTrue(state.markPrepared(PreparedFlag.EVACUATION_STARTED));
        assertFalse(state.markPrepared(PreparedFlag.EVACUATION_STARTED));
        assertTrue(state.isPrepared(PreparedFlag.EVACUATION_STARTED));

        StoryState restored = StoryState.newGame();
        restored.restore(state.snapshot());
        assertTrue(restored.isPrepared(PreparedFlag.EVACUATION_STARTED));

        assertEquals(PreparedFlag.EVACUATION_STARTED,
                PreparedFlag.fromId("PREP_EVACUATION_STARTED"));
        assertThrows(IllegalArgumentException.class,
                () -> PreparedFlag.fromId("UNKNOWN"));
        assertThrows(IllegalArgumentException.class,
                () -> state.markPrepared(null));
    }

    @Test
    void acceptsClueIdsOutsideTheCurrentC01ToC10List() {
        StoryState state = StoryState.newGame();

        assertEquals(ClueAcquisitionResult.FIRST_ACQUIRED, state.acquireClue("FUTURE_CLUE_99"));
        assertTrue(state.hasClue("FUTURE_CLUE_99"));
        assertEquals(1, state.getClueCount());
    }

    @Test
    void nullClueIdsAreRejectedByAllClueEntryPoints() {
        StoryState state = StoryState.newGame();
        state.acquireClue("C01");

        assertThrows(IllegalArgumentException.class, () -> state.acquireClue(null));
        assertThrows(IllegalArgumentException.class, () -> state.hasClue(null));
        assertThrows(IllegalArgumentException.class, () -> state.markClueUnderstood(null));
        assertThrows(IllegalArgumentException.class, () -> state.markClueVerified(null));
        assertThrows(IllegalArgumentException.class, () -> state.markClueUsed(null));

        assertEquals(1, state.getClueCount());
        assertTrue(state.hasClue("C01"));
    }

    @Test
    void restoreAcceptsFoundOnlyClueState() {
        Map<String, Set<ClueStatus>> clues = new LinkedHashMap<>();
        clues.put("C01", EnumSet.of(ClueStatus.FOUND));

        StoryState state = StoryState.newGame();
        state.restore(snapshotWithClues(clues));

        assertEquals(1, state.getClueCount());
        assertTrue(state.hasClue("C01"));
        assertTrue(state.hasClueStatus("C01", ClueStatus.FOUND));
        assertFalse(state.hasClueStatus("C01", ClueStatus.UNDERSTOOD));
        assertFalse(state.hasClueStatus("C01", ClueStatus.VERIFIED));
        assertFalse(state.hasClueStatus("C01", ClueStatus.USED));
    }

    @Test
    void restoreEmptyClueMapClearsExistingClues() {
        StoryState state = StoryState.newGame();
        state.acquireClue("C01");

        state.restore(snapshotWithClues(Collections.emptyMap()));

        assertEquals(0, state.getClueCount());
        assertFalse(state.hasClue("C01"));
        assertTrue(state.getClueIds().isEmpty());
    }

    @Test
    void restoreRejectsEmptyClueStatusSetWithoutPartialUpdate() {
        StoryState state = StoryState.newGame();
        state.acquireClue("C01");

        Map<String, Set<ClueStatus>> clues = new LinkedHashMap<>();
        clues.put("C02", EnumSet.noneOf(ClueStatus.class));

        assertThrows(IllegalArgumentException.class,
                () -> state.restore(snapshotWithClues(clues)));
        assertEquals(1, state.getClueCount());
        assertTrue(state.hasClue("C01"));
        assertFalse(state.hasClue("C02"));
    }

    @Test
    void restoreRejectsNullClueStatusWithoutPartialUpdate() {
        StoryState state = StoryState.newGame();
        state.acquireClue("C01");

        Set<ClueStatus> statuses = new LinkedHashSet<>();
        statuses.add(ClueStatus.FOUND);
        statuses.add(null);
        Map<String, Set<ClueStatus>> clues = new LinkedHashMap<>();
        clues.put("C02", statuses);

        assertThrows(IllegalArgumentException.class,
                () -> state.restore(snapshotWithClues(clues)));
        assertEquals(1, state.getClueCount());
        assertTrue(state.hasClue("C01"));
        assertFalse(state.hasClue("C02"));
    }

    @Test
    void multiClueSnapshotsUseDefensiveCopiesBothWays() {
        Set<ClueStatus> c01Statuses = new LinkedHashSet<>(EnumSet.of(ClueStatus.FOUND));
        Set<ClueStatus> c02Statuses = new LinkedHashSet<>(
                EnumSet.of(ClueStatus.FOUND, ClueStatus.UNDERSTOOD));
        Map<String, Set<ClueStatus>> input = new LinkedHashMap<>();
        input.put("C01", c01Statuses);
        input.put("C02", c02Statuses);

        StoryState.Snapshot snapshot = snapshotWithClues(input);
        c01Statuses.add(ClueStatus.USED);
        input.remove("C02");

        StoryState state = StoryState.newGame();
        state.restore(snapshot);

        assertEquals(2, state.getClueCount());
        assertTrue(state.hasClueStatus("C01", ClueStatus.FOUND));
        assertFalse(state.hasClueStatus("C01", ClueStatus.USED));
        assertTrue(state.hasClueStatus("C02", ClueStatus.FOUND));
        assertTrue(state.hasClueStatus("C02", ClueStatus.UNDERSTOOD));

        Set<String> returnedIds = state.getClueIds();
        assertThrows(UnsupportedOperationException.class, returnedIds::clear);
        Map<String, Set<ClueStatus>> returnedStates = state.getClueStates();
        assertThrows(UnsupportedOperationException.class,
                () -> returnedStates.get("C01").add(ClueStatus.USED));
        assertFalse(state.hasClueStatus("C01", ClueStatus.USED));
    }

    private static StoryState.Snapshot snapshotWithClues(Map<String, Set<ClueStatus>> clues) {
        return new StoryState.Snapshot(
                12, 0, 0, 0, 100,
                ConflictResolution.UNDECIDED,
                EnumSet.noneOf(StoryFlag.class),
                EnumSet.noneOf(PreparedFlag.class),
                clues);
    }
}
