package game.rules;

/**
 * 无状态的行动时间规则服务（ARCHITECTURE.md 5.5）。
 *
 * <p>StoryState 是剧情剩余时间的唯一长期状态来源。本类不保存剩余时间，
 * 只根据调用方传入的当前时间和成本计算一次扣除结果；调用方负责把结果写回 StoryState。
 *
 * <p>当前时间采用 StoryState / docs/story/06_STATE_AND_FLAGS.md 规定的 0–12 范围。
 * 成本必须为非负整数；时间不足时返回失败结果，不产生部分扣除。
 * 本类不处理行动是否可用、失败退款、行动去重、风险等级、装置状态或时间归零剧情事件。
 */
public final class TimeManager {

    private static final int MIN_CURRENT_TIME = 0;
    private static final int MAX_CURRENT_TIME = 12;

    /**
     * 无状态服务；构造实例不保存任何时间。
     */
    public TimeManager() {
    }

    /**
     * 计算一次时间支付结果，不修改任何外部或内部状态。
     *
     * <p>语义与原有实现保持一致：
     * <ul>
     *   <li>当前时间充足时精确扣除成本；</li>
     *   <li>时间不足时返回失败，剩余时间等于输入的当前时间；</li>
     *   <li>成本为 0 始终成功，包括当前时间为 0 时；</li>
     *   <li>仅当成功支付满足 {@code currentTime > 0 && remainingTime == 0} 时，
     *       结果中的归零转换标记为 true。</li>
     * </ul>
     *
     * <p>归零转换只是本次计算的通知；是否已经处理由 StoryState 的
     * {@code time_zero_processed} 负责，本类不读取或修改该标记。
     *
     * @param currentTime 当前剩余时间，必须在 0–12（含两端）
     * @param cost 本次行动成本，必须 >= 0
     * @return 扣除结果
     * @throws IllegalArgumentException 当前时间越界或成本为负
     */
    public TimeSpendResult evaluate(int currentTime, int cost) {
        int validatedCurrentTime = requireCurrentTime(currentTime);

        if (cost < 0) {
            throw new IllegalArgumentException("cost must be >= 0, got: " + cost);
        }

        if (cost > validatedCurrentTime) {
            return new TimeSpendResult(
                    false,
                    cost,
                    validatedCurrentTime,
                    validatedCurrentTime,
                    false);
        }

        int remainingTime = validatedCurrentTime - cost;
        boolean zeroEventTriggered = validatedCurrentTime > 0 && remainingTime == 0;
        return new TimeSpendResult(
                true,
                cost,
                validatedCurrentTime,
                remainingTime,
                zeroEventTriggered);
    }

    private static int requireCurrentTime(int currentTime) {
        if (currentTime < MIN_CURRENT_TIME || currentTime > MAX_CURRENT_TIME) {
            throw new IllegalArgumentException(
                    "currentTime must be in [" + MIN_CURRENT_TIME + ", " + MAX_CURRENT_TIME
                            + "], got: " + currentTime);
        }
        return currentTime;
    }
}
