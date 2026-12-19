package game.rules;

/**
 * StoryState 持久化的剧情布尔标记。
 *
 * <p>这里只包含当前文档已命名、且本状态模型需要保存的标记。标记的写入条件仍由后续
 * 剧情/应用层负责；StoryState 不自动从线索或数值状态推导任何标记。
 *
 * <p>未加入的标记：`pressure_system_critical`（暂未启用）、`guard_weakness_known`、
 * `counterweight_wrench`、`felt_vibration`（获取/写入条件待确认）。
 */
public enum StoryFlag {
    TIME_ZERO_PROCESSED("time_zero_processed"),
    PRESSURE_SYSTEM_UNDERSTOOD("pressure_system_understood"),
    BYPASS_CONFIRMED("bypass_confirmed"),
    COUNTERWEIGHT_PREPARED("counterweight_prepared"),
    CONTROL_ACCESS_OBTAINED("control_access_obtained"),
    MAINTENANCE_ROUTE_FOUND("maintenance_route_found"),
    D6_SETTLED("d6_settled"),
    S09_NEGOTIATION_CLOSED("s09_negotiation_closed"),
    S09_BYPASS_CLOSED("s09_bypass_closed");

    private final String id;

    StoryFlag(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    /**
     * @throws IllegalArgumentException ID 为 null、空白或不是已定义标记
     */
    public static StoryFlag fromId(String id) {
        if (id == null) {
            throw new IllegalArgumentException("flag id must not be null");
        }
        String normalizedId = id.trim();
        for (StoryFlag flag : values()) {
            if (flag.id.equals(normalizedId)) {
                return flag;
            }
        }
        throw new IllegalArgumentException("unknown story flag: " + id);
    }
}
