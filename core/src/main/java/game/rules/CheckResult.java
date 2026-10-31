package game.rules;

/**
 * 一次 D20 检定的不可变结果（ARCHITECTURE.md 5.4）。
 *
 * <p>包含界面展示所需的全部信息：属性、属性值、属性修正、额外加值、骰点、DC、
 * 总值与成功状态。该类不决定剧情后果。
 */
public final class CheckResult {

    private final Ability ability;
    private final int attributeValue;
    private final int abilityModifier;
    private final int bonus;
    private final int d20;
    private final int difficultyClass;
    private final int total;
    private final boolean success;

    CheckResult(Ability ability,
                int attributeValue,
                int abilityModifier,
                int bonus,
                int d20,
                int difficultyClass,
                int total,
                boolean success) {
        this.ability = ability;
        this.attributeValue = attributeValue;
        this.abilityModifier = abilityModifier;
        this.bonus = bonus;
        this.d20 = d20;
        this.difficultyClass = difficultyClass;
        this.total = total;
        this.success = success;
    }

    public Ability getAbility() {
        return ability;
    }

    public int getAttributeValue() {
        return attributeValue;
    }

    public int getAbilityModifier() {
        return abilityModifier;
    }

    public int getBonus() {
        return bonus;
    }

    public int getD20() {
        return d20;
    }

    public int getDifficultyClass() {
        return difficultyClass;
    }

    public int getTotal() {
        return total;
    }

    public boolean isSuccess() {
        return success;
    }

    @Override
    public String toString() {
        return "CheckResult{"
                + "ability=" + ability
                + ", attributeValue=" + attributeValue
                + ", abilityModifier=" + abilityModifier
                + ", bonus=" + bonus
                + ", d20=" + d20
                + ", difficultyClass=" + difficultyClass
                + ", total=" + total
                + ", success=" + success
                + '}';
    }
}
