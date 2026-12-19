package game.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 校验无状态 TimeManager 的扣除、失败、零成本和归零转换。 */
class TimeManagerTest {

    @Test
    void evaluatesNormalDeduction() {
        TimeSpendResult result = new TimeManager().evaluate(12, 3);

        assertTrue(result.isSuccess());
        assertEquals(3, result.getCost());
        assertEquals(12, result.getPreviousTime());
        assertEquals(9, result.getRemainingTime());
        assertFalse(result.isZeroEventTriggered());
    }

    @Test
    void rejectsInsufficientTimeWithoutPartialDeduction() {
        TimeSpendResult result = new TimeManager().evaluate(3, 4);

        assertFalse(result.isSuccess());
        assertEquals(4, result.getCost());
        assertEquals(3, result.getPreviousTime());
        assertEquals(3, result.getRemainingTime());
        assertFalse(result.isZeroEventTriggered());
    }

    @Test
    void zeroCostSucceedsAtPositiveAndZeroTime() {
        TimeManager time = new TimeManager();

        TimeSpendResult positive = time.evaluate(12, 0);
        assertTrue(positive.isSuccess());
        assertEquals(12, positive.getPreviousTime());
        assertEquals(12, positive.getRemainingTime());
        assertFalse(positive.isZeroEventTriggered());

        TimeSpendResult zero = time.evaluate(0, 0);
        assertTrue(zero.isSuccess());
        assertEquals(0, zero.getPreviousTime());
        assertEquals(0, zero.getRemainingTime());
        assertFalse(zero.isZeroEventTriggered());
    }

    @Test
    void reportsZeroOnlyOnPositiveToZeroTransition() {
        TimeManager time = new TimeManager();

        TimeSpendResult fiveToZero = time.evaluate(5, 5);
        assertTrue(fiveToZero.isSuccess());
        assertEquals(5, fiveToZero.getPreviousTime());
        assertEquals(0, fiveToZero.getRemainingTime());
        assertTrue(fiveToZero.isZeroEventTriggered());

        TimeSpendResult twelveToZero = time.evaluate(12, 12);
        assertTrue(twelveToZero.isSuccess());
        assertTrue(twelveToZero.isZeroEventTriggered());
    }

    @Test
    void timeAlreadyAtZeroDoesNotReportZeroTransition() {
        TimeManager time = new TimeManager();

        TimeSpendResult zeroCost = time.evaluate(0, 0);
        assertTrue(zeroCost.isSuccess());
        assertEquals(0, zeroCost.getRemainingTime());
        assertFalse(zeroCost.isZeroEventTriggered());

        TimeSpendResult positiveCost = time.evaluate(0, 1);
        assertFalse(positiveCost.isSuccess());
        assertEquals(0, positiveCost.getRemainingTime());
        assertFalse(positiveCost.isZeroEventTriggered());
    }

    @Test
    void rejectsNegativeCost() {
        TimeManager time = new TimeManager();

        assertThrows(IllegalArgumentException.class, () -> time.evaluate(12, -1));
        assertThrows(IllegalArgumentException.class,
                () -> time.evaluate(12, Integer.MIN_VALUE));
    }

    @Test
    void rejectsOutOfRangeCurrentTime() {
        TimeManager time = new TimeManager();

        assertThrows(IllegalArgumentException.class, () -> time.evaluate(-1, 0));
        assertThrows(IllegalArgumentException.class, () -> time.evaluate(13, 0));
        assertThrows(IllegalArgumentException.class,
                () -> time.evaluate(Integer.MIN_VALUE, 0));
        assertThrows(IllegalArgumentException.class,
                () -> time.evaluate(Integer.MAX_VALUE, 0));
    }

    @Test
    void acceptsBoundaryTimesAndCosts() {
        TimeManager time = new TimeManager();

        TimeSpendResult zeroTime = time.evaluate(0, 0);
        assertTrue(zeroTime.isSuccess());
        assertEquals(0, zeroTime.getRemainingTime());

        TimeSpendResult maxTime = time.evaluate(12, 12);
        assertTrue(maxTime.isSuccess());
        assertEquals(0, maxTime.getRemainingTime());
        assertTrue(maxTime.isZeroEventTriggered());

        TimeSpendResult tooExpensive = time.evaluate(12, 13);
        assertFalse(tooExpensive.isSuccess());
        assertEquals(12, tooExpensive.getRemainingTime());
        assertFalse(tooExpensive.isZeroEventTriggered());
    }

    @Test
    void callsAreIndependent() {
        TimeManager time = new TimeManager();

        assertEquals(9, time.evaluate(12, 3).getRemainingTime());
        assertEquals(6, time.evaluate(8, 2).getRemainingTime());
        assertEquals(9, time.evaluate(12, 3).getRemainingTime());
    }

    @Test
    void sameInstanceDoesNotRetainPreviousInput() {
        TimeManager time = new TimeManager();

        assertTrue(time.evaluate(1, 1).isZeroEventTriggered());
        assertFalse(time.evaluate(12, 3).isZeroEventTriggered());
        assertEquals(9, time.evaluate(12, 3).getRemainingTime());
        assertFalse(time.evaluate(0, 1).isSuccess());
        assertEquals(9, time.evaluate(12, 3).getRemainingTime());
        assertFalse(time.evaluate(0, 0).isZeroEventTriggered());
    }

    @Test
    void failedEvaluationsDoNotAffectLaterResults() {
        TimeManager time = new TimeManager();

        assertFalse(time.evaluate(3, 4).isSuccess());
        assertEquals(9, time.evaluate(12, 3).getRemainingTime());
        assertTrue(time.evaluate(3, 3).isZeroEventTriggered());
        assertFalse(time.evaluate(3, 4).isSuccess());
        assertEquals(9, time.evaluate(12, 3).getRemainingTime());
    }

    @Test
    void veryLargeCostFailsWithoutOverflow() {
        TimeSpendResult result = new TimeManager().evaluate(12, Integer.MAX_VALUE);

        assertFalse(result.isSuccess());
        assertEquals(12, result.getPreviousTime());
        assertEquals(12, result.getRemainingTime());
        assertFalse(result.isZeroEventTriggered());
    }

    @Test
    void zeroCostAtPositiveTimeDoesNotReportTransition() {
        TimeSpendResult result = new TimeManager().evaluate(1, 0);

        assertTrue(result.isSuccess());
        assertEquals(1, result.getRemainingTime());
        assertFalse(result.isZeroEventTriggered());
    }
}
