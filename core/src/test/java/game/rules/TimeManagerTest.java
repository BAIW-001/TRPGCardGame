package game.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 校验 TimeManager 的原子扣费、零成本、归零事件与输入边界。 */
class TimeManagerTest {

    @Test
    void paysCostAndReducesRemainingTime() {
        TimeManager time = new TimeManager(12);
        TimeSpendResult result = time.trySpend(3);

        assertTrue(result.isSuccess());
        assertEquals(3, result.getCost());
        assertEquals(12, result.getPreviousTime());
        assertEquals(9, result.getRemainingTime());
        assertFalse(result.isZeroEventTriggered());
        assertEquals(9, time.getRemainingTime());
        assertFalse(time.isExhausted());
    }

    @Test
    void payingExactlyAllTimeReachesZeroAndTriggersEvent() {
        TimeManager time = new TimeManager(5);
        TimeSpendResult result = time.trySpend(5);

        assertTrue(result.isSuccess());
        assertEquals(5, result.getPreviousTime());
        assertEquals(0, result.getRemainingTime());
        assertTrue(result.isZeroEventTriggered());
        assertEquals(0, time.getRemainingTime());
        assertTrue(time.isExhausted());
    }

    @Test
    void rejectsPaymentWhenTimeIsInsufficient() {
        TimeManager time = new TimeManager(3);
        TimeSpendResult result = time.trySpend(4);

        assertFalse(result.isSuccess());
        assertEquals(4, result.getCost());
        assertEquals(3, result.getPreviousTime());
        assertEquals(3, result.getRemainingTime());
        assertFalse(result.isZeroEventTriggered());
        assertEquals(3, time.getRemainingTime());
    }

    @Test
    void zeroCostAlwaysSucceedsWithoutChange() {
        TimeManager time = new TimeManager(12);
        TimeSpendResult result = time.trySpend(0);

        assertTrue(result.isSuccess());
        assertEquals(0, result.getCost());
        assertEquals(12, result.getPreviousTime());
        assertEquals(12, result.getRemainingTime());
        assertFalse(result.isZeroEventTriggered());
        assertEquals(12, time.getRemainingTime());
    }

    @Test
    void zeroCostAtZeroSucceedsAndDoesNotTriggerZeroEvent() {
        TimeManager time = new TimeManager(0);
        TimeSpendResult result = time.trySpend(0);

        assertTrue(result.isSuccess());
        assertEquals(0, result.getRemainingTime());
        assertFalse(result.isZeroEventTriggered());
        assertTrue(time.isExhausted());
    }

    @Test
    void rejectsIllegalInitialTime() {
        assertThrows(IllegalArgumentException.class, () -> new TimeManager(-1));
        assertThrows(IllegalArgumentException.class, () -> new TimeManager(Integer.MIN_VALUE));
    }

    @Test
    void rejectsNegativeCostWithoutChangingTime() {
        TimeManager time = new TimeManager(12);

        assertThrows(IllegalArgumentException.class, () -> time.trySpend(-1));
        assertThrows(IllegalArgumentException.class, () -> time.trySpend(Integer.MIN_VALUE));
        assertEquals(12, time.getRemainingTime());
    }

    @Test
    void zeroEventFiresOnlyOnTheTransitionFromPositiveToZero() {
        TimeManager time = new TimeManager(1);

        TimeSpendResult first = time.trySpend(1);
        assertTrue(first.isSuccess());
        assertTrue(first.isZeroEventTriggered());

        TimeSpendResult repeatedZero = time.trySpend(0);
        assertTrue(repeatedZero.isSuccess());
        assertFalse(repeatedZero.isZeroEventTriggered());

        TimeSpendResult repeatedPositive = time.trySpend(1);
        assertFalse(repeatedPositive.isSuccess());
        assertFalse(repeatedPositive.isZeroEventTriggered());
        assertEquals(0, time.getRemainingTime());
    }

    @Test
    void restoringAtZeroDoesNotRetriggerZeroEvent() {
        // 构造为 0 表示读档恢复为“已耗尽”状态，不是本次实例内的 1 -> 0 转换。
        TimeManager restored = new TimeManager(0);

        assertFalse(restored.trySpend(0).isZeroEventTriggered());
        assertFalse(restored.trySpend(1).isZeroEventTriggered());
        assertEquals(0, restored.getRemainingTime());
    }

    @Test
    void zeroCostAtOneDoesNotTriggerUntilTimeActuallyReachesZero() {
        TimeManager time = new TimeManager(1);

        for (int i = 0; i < 5; i++) {
            TimeSpendResult result = time.trySpend(0);
            assertTrue(result.isSuccess());
            assertFalse(result.isZeroEventTriggered());
        }
        assertEquals(1, time.getRemainingTime());

        assertTrue(time.trySpend(1).isZeroEventTriggered());
    }

    @Test
    void repeatedQueriesDoNotChangeTime() {
        TimeManager time = new TimeManager(7);

        for (int i = 0; i < 100; i++) {
            assertEquals(7, time.getRemainingTime());
            assertFalse(time.isExhausted());
        }
    }

    @Test
    void repeatedFailedPaymentsDoNotDeductTime() {
        TimeManager time = new TimeManager(2);

        assertFalse(time.trySpend(3).isSuccess());
        assertFalse(time.trySpend(3).isSuccess());
        assertEquals(2, time.getRemainingTime());

        TimeSpendResult exact = time.trySpend(2);
        assertTrue(exact.isSuccess());
        assertTrue(exact.isZeroEventTriggered());
    }
}
