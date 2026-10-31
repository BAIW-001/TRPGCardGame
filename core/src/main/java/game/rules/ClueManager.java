package game.rules;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 玩家已获得线索的管理服务（ARCHITECTURE.md 5.6 的“获得状态”子集）。
 *
 * <p>本类只记录线索是否已经获得，不记录“理解 / 验证 / 使用”状态，
 * 不修改 {@code pressure_system_understood}、{@code bypass_confirmed} 等剧情 flags，
 * 也不处理剧情节点、检定、时间、战斗、结局或 UI。
 *
 * <p>线索 ID 没有预设格式；任何 {@code trim()} 后非空的字符串都可以作为 ID，
 * 不要求提前注册。这样既支持当前台账中的 C01–C10，也支持后续新增线索。
 * 前后空白会被归一化，纯空白和 null 会被拒绝。
 */
public final class ClueManager {

    private Set<String> acquiredClueIds = new LinkedHashSet<>();

    /**
     * 尝试获得一条线索。
     *
     * @return 首次获得返回 {@link ClueAcquisitionResult#FIRST_ACQUIRED}；
     *         重复获得返回 {@link ClueAcquisitionResult#ALREADY_ACQUIRED}
     * @throws IllegalArgumentException ID 为 null 或 trim 后为空
     */
    public ClueAcquisitionResult acquire(String clueId) {
        String normalizedId = requireValidId(clueId);
        if (acquiredClueIds.add(normalizedId)) {
            return ClueAcquisitionResult.FIRST_ACQUIRED;
        }
        return ClueAcquisitionResult.ALREADY_ACQUIRED;
    }

    /**
     * 查询是否已经获得某条线索。
     *
     * @throws IllegalArgumentException ID 为 null 或 trim 后为空
     */
    public boolean hasClue(String clueId) {
        return acquiredClueIds.contains(requireValidId(clueId));
    }

    public int getClueCount() {
        return acquiredClueIds.size();
    }

    /**
     * 返回已获得线索的不可修改快照。
     *
     * <p>快照按获得/恢复时的插入顺序迭代；外部代码对返回集合执行
     * {@code add/remove/clear} 会抛出 {@link UnsupportedOperationException}，
     * 且不会影响内部状态。
     */
    public Set<String> getClues() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(acquiredClueIds));
    }

    /**
     * 用给定集合替换当前已获得线索状态。
     *
     * <p>先完整验证并去重，再一次性替换；任一 ID 非法时抛出异常且保留原状态，
     * 不会留下部分更新。传入空集合会清空状态。
     *
     * @throws IllegalArgumentException 集合为 null，或包含 null/空白 ID
     */
    public void restore(Collection<String> clueIds) {
        if (clueIds == null) {
            throw new IllegalArgumentException("clueIds must not be null");
        }

        LinkedHashSet<String> restored = new LinkedHashSet<>();
        for (String clueId : clueIds) {
            restored.add(requireValidId(clueId));
        }
        acquiredClueIds = restored;
    }

    private static String requireValidId(String clueId) {
        if (clueId == null) {
            throw new IllegalArgumentException("clueId must not be null");
        }
        String normalizedId = clueId.trim();
        if (normalizedId.isEmpty()) {
            throw new IllegalArgumentException("clueId must not be blank");
        }
        return normalizedId;
    }
}
