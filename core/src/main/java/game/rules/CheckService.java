package game.rules;

/**
 * 统一的 D20 检定服务（ARCHITECTURE.md 5.4）。
 *
 * <p>规则唯一来源：GAME_DESIGN.md 3.2/3.3。
 * <ul>
 *   <li>属性修正：{@code M = floor((A - 10) / 2)}</li>
 *   <li>检定总值：{@code total = d20 + M + B}</li>
 *   <li>成功条件：{@code total >= DC}</li>
 * </ul>
 *
 * <p>输入契约：{@code ability} 非空；{@code attributeValue >= 1}；{@code difficultyClass >= 1}；
 * {@code d20} 在 1–20（含两端）；{@code bonus} 可为负数、零或正数，但总值必须落在 {@code int} 范围内。
 * 非法输入统一抛出 {@link IllegalArgumentException}，不做静默修正。
 */
public final class CheckService {

    private final DiceRoller diceRoller;

    public CheckService() {
        this(new RandomDiceRoller());
    }

    /**
     * 使用注入的骰点来源。测试可传入固定值（例如 {@code () -> 20}）。
     */
    public CheckService(DiceRoller diceRoller) {
        if (diceRoller == null) {
            throw new IllegalArgumentException("diceRoller must not be null");
        }
        this.diceRoller = diceRoller;
    }

    /**
     * 掷 d20 并结算一次检定。
     *
     * @throws IllegalArgumentException 输入非法，或骰点来源返回 1–20 之外的值
     */
    public CheckResult roll(Ability ability, int attributeValue, int difficultyClass, int bonus) {
        int d20 = diceRoller.rollD20();
        return resolve(ability, attributeValue, difficultyClass, bonus, d20);
    }

    /**
     * 使用已知骰点进行纯计算，不触发随机数。适用于测试、界面预览与回放已结算结果。
     *
     * @throws IllegalArgumentException 输入非法或总值超出 {@code int} 范围
     */
    public static CheckResult resolve(Ability ability,
                                      int attributeValue,
                                      int difficultyClass,
                                      int bonus,
                                      int d20) {
        if (ability == null) {
            throw new IllegalArgumentException("ability must not be null");
        }

        int modifier = abilityModifier(attributeValue);

        if (difficultyClass < 1) {
            throw new IllegalArgumentException("difficultyClass must be >= 1, got: " + difficultyClass);
        }
        if (d20 < 1 || d20 > 20) {
            throw new IllegalArgumentException("d20 must be in [1, 20], got: " + d20);
        }

        int total;
        try {
            total = Math.addExact(Math.addExact(d20, modifier), bonus);
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("check total is outside the int range", e);
        }

        return new CheckResult(
                ability,
                attributeValue,
                modifier,
                bonus,
                d20,
                difficultyClass,
                total,
                total >= difficultyClass);
    }

    /**
     * 按数学向下取整计算属性修正。
     *
     * <p>必须使用 {@link Math#floorDiv(int, int)}：Java 的整数除法向零截断，
     * 直接使用 {@code /} 会让 A = 9 得到 0，而数学公式要求 -1。
     *
     * @throws IllegalArgumentException 属性值小于 1
     */
    public static int abilityModifier(int attributeValue) {
        if (attributeValue < 1) {
            throw new IllegalArgumentException("attributeValue must be >= 1, got: " + attributeValue);
        }
        return Math.floorDiv(attributeValue - 10, 2);
    }
}
