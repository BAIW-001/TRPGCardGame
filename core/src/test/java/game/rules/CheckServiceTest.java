package game.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

/** 校验 CheckService 的 D20 公式、数学取整、边界与输入契约。 */
class CheckServiceTest {

    @Test
    void d20RollOfOneIsReportedAndCanFail() {
        CheckResult result = CheckService.resolve(Ability.PERCEPTION, 14, 10, 0, 1);

        assertEquals(Ability.PERCEPTION, result.getAbility());
        assertEquals(14, result.getAttributeValue());
        assertEquals(1, result.getD20());
        assertEquals(2, result.getAbilityModifier());
        assertEquals(0, result.getBonus());
        assertEquals(10, result.getDifficultyClass());
        assertEquals(3, result.getTotal());
        assertFalse(result.isSuccess());
    }

    @Test
    void d20RollOfTwentyIsReportedAndCanSucceed() {
        CheckResult result = CheckService.resolve(Ability.PERCEPTION, 10, 20, 0, 20);

        assertEquals(20, result.getD20());
        assertEquals(20, result.getTotal());
        assertTrue(result.isSuccess());
    }

    @Test
    void abilityTenHasZeroModifier() {
        assertEquals(0, CheckService.abilityModifier(10));
    }

    @Test
    void abilityFourteenHasPlusTwoModifier() {
        assertEquals(2, CheckService.abilityModifier(14));
    }

    @Test
    void abilityNineUsesMathematicalFloor() {
        assertEquals(-1, CheckService.abilityModifier(9));
    }

    @Test
    void abilityEightUsesMathematicalFloor() {
        assertEquals(-1, CheckService.abilityModifier(8));
    }

    @Test
    void abilitySevenUsesMathematicalFloor() {
        assertEquals(-2, CheckService.abilityModifier(7));
    }

    @Test
    void totalEqualToDifficultyClassSucceeds() {
        CheckResult result = CheckService.resolve(Ability.KNOWLEDGE, 10, 10, 0, 10);

        assertEquals(10, result.getTotal());
        assertEquals(10, result.getDifficultyClass());
        assertTrue(result.isSuccess());
    }

    @Test
    void totalBelowDifficultyClassFails() {
        CheckResult result = CheckService.resolve(Ability.KNOWLEDGE, 10, 10, 0, 9);

        assertEquals(9, result.getTotal());
        assertFalse(result.isSuccess());
    }

    @Test
    void negativeBonusIsApplied() {
        CheckResult result = CheckService.resolve(Ability.PERSUASION, 12, 8, -3, 10);

        assertEquals(1, result.getAbilityModifier());
        assertEquals(-3, result.getBonus());
        assertEquals(8, result.getTotal());
        assertTrue(result.isSuccess());
    }

    @Test
    void positiveBonusIsApplied() {
        CheckResult result = CheckService.resolve(Ability.MECHANICS, 10, 12, 2, 10);

        assertEquals(2, result.getBonus());
        assertEquals(12, result.getTotal());
        assertTrue(result.isSuccess());
    }

    @Test
    void rejectsOutOfRangeDiceRolls() {
        assertThrows(IllegalArgumentException.class,
                () -> CheckService.resolve(Ability.PERCEPTION, 10, 10, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> CheckService.resolve(Ability.PERCEPTION, 10, 10, 0, 21));
    }

    @Test
    void rejectsOtherInvalidInputs() {
        assertThrows(IllegalArgumentException.class,
                () -> CheckService.resolve(null, 10, 10, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> CheckService.resolve(Ability.PERCEPTION, 0, 10, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> CheckService.resolve(Ability.PERCEPTION, 10, 0, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> new CheckService(null));
        assertThrows(IllegalArgumentException.class,
                () -> new CheckService(() -> 0).roll(Ability.PERCEPTION, 10, 10, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new CheckService(() -> 21).roll(Ability.PERCEPTION, 10, 10, 0));
        assertThrows(IllegalArgumentException.class,
                () -> CheckService.resolve(Ability.PERCEPTION, 10, 10, Integer.MAX_VALUE, 20));
    }

    @Test
    void randomDiceRollerStaysWithinOneToTwenty() {
        RandomDiceRoller roller = new RandomDiceRoller(new Random(20261017L));

        for (int i = 0; i < 5000; i++) {
            int roll = roller.rollD20();
            assertTrue(roll >= 1 && roll <= 20, "roll out of range: " + roll);
        }
    }

    /** 默认构造使用真实随机源；这里只验证公式不变量，不依赖具体骰点。 */
    @Test
    void defaultServiceProducesConsistentResults() {
        CheckResult result = new CheckService().roll(Ability.MECHANICS, 10, 10, 0);

        assertTrue(result.getD20() >= 1 && result.getD20() <= 20);
        assertEquals(result.getD20() + result.getAbilityModifier() + result.getBonus(), result.getTotal());
        assertEquals(result.getTotal() >= result.getDifficultyClass(), result.isSuccess());
    }

    @Test
    void exposesTheFourExistingAbilityNames() {
        assertEquals("察觉", Ability.PERCEPTION.getDisplayName());
        assertEquals("交涉", Ability.PERSUASION.getDisplayName());
        assertEquals("学识", Ability.KNOWLEDGE.getDisplayName());
        assertEquals("机械", Ability.MECHANICS.getDisplayName());
    }

    @Test
    void invalidAbilityDoesNotConsumeDiceRoll() {
        CountingDiceRoller dice = new CountingDiceRoller(10);
        CheckService service = new CheckService(dice);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.roll(null, 10, 10, 0));

        assertTrue(error.getMessage().contains("ability"));
        assertEquals(0, dice.getCalls());
    }

    @Test
    void invalidAttributeDoesNotConsumeDiceRoll() {
        CountingDiceRoller dice = new CountingDiceRoller(10);
        CheckService service = new CheckService(dice);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.roll(Ability.PERCEPTION, 0, 10, 0));

        assertTrue(error.getMessage().contains("attributeValue"));
        assertEquals(0, dice.getCalls());
    }

    @Test
    void invalidDifficultyClassDoesNotConsumeDiceRoll() {
        CountingDiceRoller dice = new CountingDiceRoller(10);
        CheckService service = new CheckService(dice);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.roll(Ability.PERCEPTION, 10, 0, 0));

        assertTrue(error.getMessage().contains("difficultyClass"));
        assertEquals(0, dice.getCalls());
    }

    @Test
    void totalRangeOverflowDoesNotConsumeDiceRoll() {
        CountingDiceRoller positiveDice = new CountingDiceRoller(10);
        CountingDiceRoller negativeDice = new CountingDiceRoller(10);

        IllegalArgumentException positiveError = assertThrows(IllegalArgumentException.class,
                () -> new CheckService(positiveDice)
                        .roll(Ability.PERCEPTION, 10, 10, Integer.MAX_VALUE));
        IllegalArgumentException negativeError = assertThrows(IllegalArgumentException.class,
                () -> new CheckService(negativeDice)
                        .roll(Ability.PERCEPTION, 1, 10, Integer.MIN_VALUE));

        assertTrue(positiveError.getMessage().contains("int range"));
        assertTrue(negativeError.getMessage().contains("int range"));
        assertEquals(0, positiveDice.getCalls());
        assertEquals(0, negativeDice.getCalls());
    }

    @Test
    void validRollConsumesExactlyOneDiceRollAndKeepsResults() {
        CountingDiceRoller dice = new CountingDiceRoller(10);
        CheckResult result = new CheckService(dice).roll(Ability.PERCEPTION, 14, 10, 0);

        assertEquals(1, dice.getCalls());
        assertEquals(10, result.getD20());
        assertEquals(2, result.getAbilityModifier());
        assertEquals(12, result.getTotal());
        assertTrue(result.isSuccess());
    }

    @Test
    void validNegativeBonusConsumesOneRollAndKeepsResults() {
        CountingDiceRoller dice = new CountingDiceRoller(10);
        CheckResult result = new CheckService(dice).roll(Ability.PERSUASION, 12, 9, -2);

        assertEquals(1, dice.getCalls());
        assertEquals(1, result.getAbilityModifier());
        assertEquals(-2, result.getBonus());
        assertEquals(9, result.getTotal());
        assertTrue(result.isSuccess());
    }

    @Test
    void validPositiveBonusConsumesOneRollAndKeepsResults() {
        CountingDiceRoller dice = new CountingDiceRoller(10);
        CheckResult result = new CheckService(dice).roll(Ability.MECHANICS, 10, 12, 2);

        assertEquals(1, dice.getCalls());
        assertEquals(0, result.getAbilityModifier());
        assertEquals(2, result.getBonus());
        assertEquals(12, result.getTotal());
        assertTrue(result.isSuccess());
    }

    private static final class CountingDiceRoller implements DiceRoller {

        private final int value;
        private int calls;

        private CountingDiceRoller(int value) {
            this.value = value;
        }

        @Override
        public int rollD20() {
            calls++;
            return value;
        }

        private int getCalls() {
            return calls;
        }
    }
}
