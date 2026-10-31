package game.rules;

/**
 * 一次行动时间支付的结果。
 *
 * <p>支付失败时 {@code success == false}，且 {@code remainingTime == previousTime}，
 * 不会发生部分扣除。归零事件只会在本次支付首次把时间从正数变为 0 时标记一次。
 */
public final class TimeSpendResult {

    private final boolean success;
    private final int cost;
    private final int previousTime;
    private final int remainingTime;
    private final boolean zeroEventTriggered;

    TimeSpendResult(boolean success,
                    int cost,
                    int previousTime,
                    int remainingTime,
                    boolean zeroEventTriggered) {
        this.success = success;
        this.cost = cost;
        this.previousTime = previousTime;
        this.remainingTime = remainingTime;
        this.zeroEventTriggered = zeroEventTriggered;
    }

    public boolean isSuccess() {
        return success;
    }

    /**
     * 请求支付的成本；失败时仍返回请求值，便于界面提示“还差多少时间”。
     */
    public int getCost() {
        return cost;
    }

    public int getPreviousTime() {
        return previousTime;
    }

    public int getRemainingTime() {
        return remainingTime;
    }

    /**
     * 本次支付是否首次触发 {@code EVT_TIME_ZERO_01}。
     *
     * <p>只有成功支付且 {@code previousTime > 0 && remainingTime == 0} 时为 true。
     * 重复调用、零成本调用或构造为 0 的恢复状态都不会重复触发。
     */
    public boolean isZeroEventTriggered() {
        return zeroEventTriggered;
    }

    @Override
    public String toString() {
        return "TimeSpendResult{"
                + "success=" + success
                + ", cost=" + cost
                + ", previousTime=" + previousTime
                + ", remainingTime=" + remainingTime
                + ", zeroEventTriggered=" + zeroEventTriggered
                + '}';
    }
}
