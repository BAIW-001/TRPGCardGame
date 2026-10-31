package game.rules;

/**
 * 一次线索获取操作的结果。
 *
 * <p>调用方可以据此区分首次获得与重复提交，而不是只拿到一个含义模糊的布尔值。
 */
public enum ClueAcquisitionResult {
    FIRST_ACQUIRED,
    ALREADY_ACQUIRED
}
