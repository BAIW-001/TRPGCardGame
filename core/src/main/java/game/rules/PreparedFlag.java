package game.rules;

/**
 * docs/story/06_STATE_AND_FLAGS.md 的 prepared_flags 中已定义的成员。
 *
 * <p>S08 的其他准备成员 ID 尚未定义，因此暂不加入本枚举。
 */
public enum PreparedFlag {
    EVACUATION_STARTED("PREP_EVACUATION_STARTED");

    private final String id;

    PreparedFlag(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    /**
     * @throws IllegalArgumentException ID 为 null、空白或不是已定义准备标记
     */
    public static PreparedFlag fromId(String id) {
        if (id == null) {
            throw new IllegalArgumentException("prepared flag id must not be null");
        }
        String normalizedId = id.trim();
        for (PreparedFlag flag : values()) {
            if (flag.id.equals(normalizedId)) {
                return flag;
            }
        }
        throw new IllegalArgumentException("unknown prepared flag: " + id);
    }
}
