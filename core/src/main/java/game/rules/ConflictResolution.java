package game.rules;

/**
 * 最终冲突结果（docs/story/06_STATE_AND_FLAGS.md 的 conflict_resolution 枚举）。
 */
public enum ConflictResolution {
    UNDECIDED,
    BLOCKADE,
    EVACUATION,
    RECONSTRUCTION
}
