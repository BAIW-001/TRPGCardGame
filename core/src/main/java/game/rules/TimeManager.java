package game.rules;

/**
 * 通用行动时间状态与成本支付（ARCHITECTURE.md 5.5）。
 *
 * <p>权威规则：
 * <ul>
 *   <li>默认成本见 {@code GAME_DESIGN.md} 4.2；</li>
 *   <li>剧情节点显式成本覆盖默认值（{@code STORY_DESIGN.md} 6）；</li>
 *   <li>初始值由章节配置提供（当前章节为 {@code docs/story/06_STATE_AND_FLAGS.md} 中的 12）。</li>
 * </ul>
 *
 * <p>本类不解析 Markdown、不判断节点是否开放、不决定失败后果或结局，也不修改剧情标记。
 * 调用方必须把已经解析好的最终成本传给 {@link #trySpend(int)}。
 *
 * <p>时间只减不增；文档没有定义恢复机制，因此本类不提供增加时间的 API。
 * 新游戏应传入正数初值（当前章节为 12）；读档恢复也使用构造函数，允许保存值为 0 的
 * 已耗尽状态。构造为 0 不会触发归零事件。
 */
public final class TimeManager {

    private int remainingTime;

    /**
     * @param initialTime 初始/恢复后的剩余时间，必须 >= 0；0 表示已耗尽
     * @throws IllegalArgumentException 初始时间为负
     */
    public TimeManager(int initialTime) {
        if (initialTime < 0) {
            throw new IllegalArgumentException("initialTime must be >= 0, got: " + initialTime);
        }
        this.remainingTime = initialTime;
    }

    public int getRemainingTime() {
        return remainingTime;
    }

    public boolean isExhausted() {
        return remainingTime == 0;
    }

    /**
     * 尝试一次性支付行动成本。
     *
     * <p>语义：
     * <ul>
     *   <li>{@code cost < 0}：非法输入，抛出 {@link IllegalArgumentException}；</li>
     *   <li>{@code cost > remainingTime}：支付失败，剩余时间不变，不部分扣除；</li>
     *   <li>{@code cost <= remainingTime}：支付成功，精确扣除 {@code cost}；</li>
     *   <li>若支付后时间从正数变为 0，结果标记
     *       {@link TimeSpendResult#isZeroEventTriggered()} 为 true；该通知只在本次转换出现一次，
     *       之后的调用不会重复触发。</li>
     * </ul>
     *
     * <p>零成本支付始终成功，包括剩余时间为 0 时；零成本不会触发归零事件。
     *
     * @throws IllegalArgumentException 成本为负
     */
    public TimeSpendResult trySpend(int cost) {
        if (cost < 0) {
            throw new IllegalArgumentException("cost must be >= 0, got: " + cost);
        }

        int previousTime = remainingTime;
        if (cost > previousTime) {
            return new TimeSpendResult(false, cost, previousTime, previousTime, false);
        }

        remainingTime = previousTime - cost;
        boolean zeroEventTriggered = previousTime > 0 && remainingTime == 0;
        return new TimeSpendResult(
                true,
                cost,
                previousTime,
                remainingTime,
                zeroEventTriggered);
    }
}
