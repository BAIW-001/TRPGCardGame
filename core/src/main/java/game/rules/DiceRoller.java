package game.rules;

/**
 * d20 骰点来源。
 *
 * <p>实现必须返回 1–20（含 1 和 20）。通过注入该接口，测试可以固定骰点，
 * 正常游戏可以使用真实随机源。
 */
@FunctionalInterface
public interface DiceRoller {

    /**
     * @return 1 到 20（含两端）的整数
     */
    int rollD20();
}
