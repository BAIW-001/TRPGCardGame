package game.rules;

import java.util.Random;

/**
 * 基于 {@link Random} 的 d20 实现，范围严格为 1–20。
 */
public final class RandomDiceRoller implements DiceRoller {

    private final Random random;

    public RandomDiceRoller() {
        this(new Random());
    }

    /**
     * 允许注入固定种子的 {@link Random}，便于复现随机结果。
     */
    public RandomDiceRoller(Random random) {
        if (random == null) {
            throw new IllegalArgumentException("random must not be null");
        }
        this.random = random;
    }

    @Override
    public int rollD20() {
        // nextInt(20) 产生 0–19，加 1 后严格落在 1–20。
        return random.nextInt(20) + 1;
    }
}
