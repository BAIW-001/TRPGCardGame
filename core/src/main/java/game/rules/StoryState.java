package game.rules;

import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 剧情持久状态的统一数据模型。
 *
 * <p>保存 docs/story/06_STATE_AND_FLAGS.md 中已定义的剧情数值、flags、已获取线索与四态线索状态。
 * 不负责检定、时间扣除、自动获得线索、剧情节点执行、结局判定、JSON 或 UI。
 *
 * <p>线索状态使用独立的逐线索映射，而不是只保存一个已获得线索 ID 的集合：
 * {@code FOUND} 是 {@code UNDERSTOOD / VERIFIED / USED} 的前置条件；三者之间没有额外顺序，
 * 因为文档没有定义这种顺序。剧情 flag 与线索状态互不自动推导。
 */
public final class StoryState {

    private static final int INITIAL_TIME_REMAINING = 12;
    private static final int MIN_TIME_REMAINING = 0;
    private static final int MAX_TIME_REMAINING = 12;

    private static final int MIN_LEVEL = 0;
    private static final int MAX_LEVEL = 3;

    private static final int INITIAL_SEAL_INTEGRITY = 100;
    private static final int MIN_SEAL_INTEGRITY = 0;
    private static final int MAX_SEAL_INTEGRITY = 100;

    private int timeRemaining = INITIAL_TIME_REMAINING;
    private int riskLevel;
    private int enemyAlert;
    private int npcTrustMare;
    private int sealIntegrity = INITIAL_SEAL_INTEGRITY;
    private ConflictResolution conflictResolution = ConflictResolution.UNDECIDED;
    private EnumSet<StoryFlag> flags = EnumSet.noneOf(StoryFlag.class);
    private EnumSet<PreparedFlag> preparedFlags = EnumSet.noneOf(PreparedFlag.class);
    private LinkedHashMap<String, EnumSet<ClueStatus>> clueStates = new LinkedHashMap<>();

    private StoryState() {
    }

    public static StoryState newGame() {
        return new StoryState();
    }

    public int getTimeRemaining() {
        return timeRemaining;
    }

    /**
     * @throws IllegalArgumentException 不在文档规定的 0–12 范围内
     */
    public void setTimeRemaining(int timeRemaining) {
        this.timeRemaining = requireRange(
                "timeRemaining", timeRemaining, MIN_TIME_REMAINING, MAX_TIME_REMAINING);
    }

    public int getRiskLevel() {
        return riskLevel;
    }

    /**
     * @throws IllegalArgumentException 不在文档规定的 0–3 范围内
     */
    public void setRiskLevel(int riskLevel) {
        this.riskLevel = requireRange("riskLevel", riskLevel, MIN_LEVEL, MAX_LEVEL);
    }

    public int getEnemyAlert() {
        return enemyAlert;
    }

    /**
     * @throws IllegalArgumentException 不在文档规定的 0–3 范围内
     */
    public void setEnemyAlert(int enemyAlert) {
        this.enemyAlert = requireRange("enemyAlert", enemyAlert, MIN_LEVEL, MAX_LEVEL);
    }

    public int getNpcTrustMare() {
        return npcTrustMare;
    }

    /**
     * @throws IllegalArgumentException 不在文档规定的 0–3 范围内
     */
    public void setNpcTrustMare(int npcTrustMare) {
        this.npcTrustMare = requireRange("npcTrustMare", npcTrustMare, MIN_LEVEL, MAX_LEVEL);
    }

    public int getSealIntegrity() {
        return sealIntegrity;
    }

    /**
     * 设置剧情侧永久装置完整度。战斗局部 {@code battle_seal_integrity} 不属于该状态。
     *
     * @throws IllegalArgumentException 不在文档规定的 0–100 范围内
     */
    public void setSealIntegrity(int sealIntegrity) {
        this.sealIntegrity = requireRange(
                "sealIntegrity", sealIntegrity, MIN_SEAL_INTEGRITY, MAX_SEAL_INTEGRITY);
    }

    public ConflictResolution getConflictResolution() {
        return conflictResolution;
    }

    /**
     * @throws IllegalArgumentException 值为 null
     */
    public void setConflictResolution(ConflictResolution conflictResolution) {
        if (conflictResolution == null) {
            throw new IllegalArgumentException("conflictResolution must not be null");
        }
        this.conflictResolution = conflictResolution;
    }

    public boolean isFlagSet(StoryFlag flag) {
        if (flag == null) {
            throw new IllegalArgumentException("flag must not be null");
        }
        return flags.contains(flag);
    }

    /**
     * 设置或清除一个剧情 flag。重复设置同一值是无副作用的稳定操作。
     */
    public void setFlag(StoryFlag flag, boolean value) {
        if (flag == null) {
            throw new IllegalArgumentException("flag must not be null");
        }
        if (value) {
            flags.add(flag);
        } else {
            flags.remove(flag);
        }
    }

    public Set<StoryFlag> getFlags() {
        return Collections.unmodifiableSet(flags.clone());
    }

    public boolean isPrepared(PreparedFlag flag) {
        if (flag == null) {
            throw new IllegalArgumentException("prepared flag must not be null");
        }
        return preparedFlags.contains(flag);
    }

    /**
     * 标记一个已定义准备项完成。重复标记是无副作用的稳定操作。
     */
    public boolean markPrepared(PreparedFlag flag) {
        if (flag == null) {
            throw new IllegalArgumentException("prepared flag must not be null");
        }
        return preparedFlags.add(flag);
    }

    public Set<PreparedFlag> getPreparedFlags() {
        return Collections.unmodifiableSet(preparedFlags.clone());
    }

    /**
     * 获取线索。首次获取加入 {@code FOUND} 状态，重复获取不重复计数。
     *
     * @throws IllegalArgumentException ID 为 null 或 trim 后为空
     */
    public ClueAcquisitionResult acquireClue(String clueId) {
        String normalizedId = normalizeClueId(clueId);
        if (clueStates.containsKey(normalizedId)) {
            return ClueAcquisitionResult.ALREADY_ACQUIRED;
        }
        clueStates.put(normalizedId, EnumSet.of(ClueStatus.FOUND));
        return ClueAcquisitionResult.FIRST_ACQUIRED;
    }

    public boolean hasClue(String clueId) {
        return clueStates.containsKey(normalizeClueId(clueId));
    }

    public int getClueCount() {
        return clueStates.size();
    }

    public Set<String> getClueIds() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(clueStates.keySet()));
    }

    public boolean hasClueStatus(String clueId, ClueStatus status) {
        if (status == null) {
            throw new IllegalArgumentException("clue status must not be null");
        }
        EnumSet<ClueStatus> statuses = clueStates.get(normalizeClueId(clueId));
        return statuses != null && statuses.contains(status);
    }

    /**
     * 返回一条线索的不可修改状态快照；尚未获得时返回空集合。
     */
    public Set<ClueStatus> getClueStatuses(String clueId) {
        EnumSet<ClueStatus> statuses = clueStates.get(normalizeClueId(clueId));
        if (statuses == null) {
            return Collections.emptySet();
        }
        return Collections.unmodifiableSet(statuses.clone());
    }

    /**
     * 返回全部线索状态的深防御性快照。
     */
    public Map<String, Set<ClueStatus>> getClueStates() {
        LinkedHashMap<String, Set<ClueStatus>> snapshot = new LinkedHashMap<>();
        for (Map.Entry<String, EnumSet<ClueStatus>> entry : clueStates.entrySet()) {
            snapshot.put(entry.getKey(), Collections.unmodifiableSet(entry.getValue().clone()));
        }
        return Collections.unmodifiableMap(snapshot);
    }

    /**
     * @throws IllegalArgumentException 线索尚未获得
     */
    public boolean markClueUnderstood(String clueId) {
        return markClueStatus(clueId, ClueStatus.UNDERSTOOD);
    }

    /**
     * @throws IllegalArgumentException 线索尚未获得
     */
    public boolean markClueVerified(String clueId) {
        return markClueStatus(clueId, ClueStatus.VERIFIED);
    }

    /**
     * @throws IllegalArgumentException 线索尚未获得
     */
    public boolean markClueUsed(String clueId) {
        return markClueStatus(clueId, ClueStatus.USED);
    }

    private boolean markClueStatus(String clueId, ClueStatus status) {
        String normalizedId = normalizeClueId(clueId);
        EnumSet<ClueStatus> statuses = clueStates.get(normalizedId);
        if (statuses == null) {
            throw new IllegalArgumentException("clue must be acquired before status change: " + normalizedId);
        }
        return statuses.add(status);
    }

    public Snapshot snapshot() {
        return new Snapshot(
                timeRemaining,
                riskLevel,
                enemyAlert,
                npcTrustMare,
                sealIntegrity,
                conflictResolution,
                flags,
                preparedFlags,
                clueStates);
    }

    /**
     * 用快照原子替换当前状态。所有字段和线索状态验证通过后才写入；
     * 任一非法输入都会抛出异常并保留原状态。
     *
     * @throws IllegalArgumentException 快照为 null，或包含非法数值/flag/线索状态
     */
    public void restore(Snapshot snapshot) {
        if (snapshot == null) {
            throw new IllegalArgumentException("snapshot must not be null");
        }

        int newTimeRemaining = requireRange(
                "timeRemaining", snapshot.getTimeRemaining(), MIN_TIME_REMAINING, MAX_TIME_REMAINING);
        int newRiskLevel = requireRange("riskLevel", snapshot.getRiskLevel(), MIN_LEVEL, MAX_LEVEL);
        int newEnemyAlert = requireRange("enemyAlert", snapshot.getEnemyAlert(), MIN_LEVEL, MAX_LEVEL);
        int newNpcTrustMare = requireRange(
                "npcTrustMare", snapshot.getNpcTrustMare(), MIN_LEVEL, MAX_LEVEL);
        int newSealIntegrity = requireRange(
                "sealIntegrity", snapshot.getSealIntegrity(), MIN_SEAL_INTEGRITY, MAX_SEAL_INTEGRITY);

        ConflictResolution newConflictResolution = snapshot.getConflictResolution();
        if (newConflictResolution == null) {
            throw new IllegalArgumentException("conflictResolution must not be null");
        }

        EnumSet<StoryFlag> newFlags = copyStoryFlags(snapshot.getFlags());
        EnumSet<PreparedFlag> newPreparedFlags = copyPreparedFlags(snapshot.getPreparedFlags());
        LinkedHashMap<String, EnumSet<ClueStatus>> newClueStates =
                copyAndValidateClues(snapshot.getClueStates());

        timeRemaining = newTimeRemaining;
        riskLevel = newRiskLevel;
        enemyAlert = newEnemyAlert;
        npcTrustMare = newNpcTrustMare;
        sealIntegrity = newSealIntegrity;
        conflictResolution = newConflictResolution;
        flags = newFlags;
        preparedFlags = newPreparedFlags;
        clueStates = newClueStates;
    }

    private static int requireRange(String name, int value, int minimum, int maximum) {
        if (value < minimum || value > maximum) {
            throw new IllegalArgumentException(
                    name + " must be in [" + minimum + ", " + maximum + "], got: " + value);
        }
        return value;
    }

    private static String normalizeClueId(String clueId) {
        if (clueId == null) {
            throw new IllegalArgumentException("clueId must not be null");
        }
        String normalizedId = clueId.trim();
        if (normalizedId.isEmpty()) {
            throw new IllegalArgumentException("clueId must not be blank");
        }
        return normalizedId;
    }

    private static EnumSet<StoryFlag> copyStoryFlags(Set<StoryFlag> source) {
        if (source == null) {
            throw new IllegalArgumentException("flags must not be null");
        }
        EnumSet<StoryFlag> copy = EnumSet.noneOf(StoryFlag.class);
        for (StoryFlag flag : source) {
            if (flag == null) {
                throw new IllegalArgumentException("flag must not be null");
            }
            copy.add(flag);
        }
        return copy;
    }

    private static EnumSet<PreparedFlag> copyPreparedFlags(Set<PreparedFlag> source) {
        if (source == null) {
            throw new IllegalArgumentException("preparedFlags must not be null");
        }
        EnumSet<PreparedFlag> copy = EnumSet.noneOf(PreparedFlag.class);
        for (PreparedFlag flag : source) {
            if (flag == null) {
                throw new IllegalArgumentException("prepared flag must not be null");
            }
            copy.add(flag);
        }
        return copy;
    }

    private static Map<String, Set<ClueStatus>> copyClueStatesForSnapshot(
            Map<String, ? extends Set<ClueStatus>> source) {
        if (source == null) {
            throw new IllegalArgumentException("clueStates must not be null");
        }
        LinkedHashMap<String, Set<ClueStatus>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, ? extends Set<ClueStatus>> entry : source.entrySet()) {
            if (entry.getValue() == null) {
                throw new IllegalArgumentException("clue status set must not be null");
            }
            copy.put(entry.getKey(), Collections.unmodifiableSet(new LinkedHashSet<>(entry.getValue())));
        }
        return Collections.unmodifiableMap(copy);
    }

    private static LinkedHashMap<String, EnumSet<ClueStatus>> copyAndValidateClues(
            Map<String, ? extends Set<ClueStatus>> source) {
        if (source == null) {
            throw new IllegalArgumentException("clueStates must not be null");
        }

        LinkedHashMap<String, EnumSet<ClueStatus>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, ? extends Set<ClueStatus>> entry : source.entrySet()) {
            String clueId = normalizeClueId(entry.getKey());
            Set<ClueStatus> statuses = entry.getValue();
            if (statuses == null || statuses.isEmpty()) {
                throw new IllegalArgumentException("clue status set must not be empty: " + clueId);
            }
            if (!statuses.contains(ClueStatus.FOUND)) {
                throw new IllegalArgumentException("clue status must include FOUND: " + clueId);
            }
            if (copy.containsKey(clueId)) {
                throw new IllegalArgumentException("duplicate clue id after normalization: " + clueId);
            }

            EnumSet<ClueStatus> statusCopy = EnumSet.noneOf(ClueStatus.class);
            for (ClueStatus status : statuses) {
                if (status == null) {
                    throw new IllegalArgumentException("clue status must not be null: " + clueId);
                }
                statusCopy.add(status);
            }
            copy.put(clueId, statusCopy);
        }
        return copy;
    }

    /**
     * 不可变剧情状态快照。构造时防御性复制集合；数值范围和线索状态在
     * {@link StoryState#restore(Snapshot)} 中统一验证。
     */
    public static final class Snapshot {

        private final int timeRemaining;
        private final int riskLevel;
        private final int enemyAlert;
        private final int npcTrustMare;
        private final int sealIntegrity;
        private final ConflictResolution conflictResolution;
        private final Set<StoryFlag> flags;
        private final Set<PreparedFlag> preparedFlags;
        private final Map<String, Set<ClueStatus>> clueStates;

        public Snapshot(int timeRemaining,
                        int riskLevel,
                        int enemyAlert,
                        int npcTrustMare,
                        int sealIntegrity,
                        ConflictResolution conflictResolution,
                        Set<StoryFlag> flags,
                        Set<PreparedFlag> preparedFlags,
                        Map<String, ? extends Set<ClueStatus>> clueStates) {
            this.timeRemaining = timeRemaining;
            this.riskLevel = riskLevel;
            this.enemyAlert = enemyAlert;
            this.npcTrustMare = npcTrustMare;
            this.sealIntegrity = sealIntegrity;
            this.conflictResolution = conflictResolution;
            this.flags = Collections.unmodifiableSet(copyStoryFlags(flags));
            this.preparedFlags = Collections.unmodifiableSet(copyPreparedFlags(preparedFlags));
            this.clueStates = copyClueStatesForSnapshot(clueStates);
        }

        public int getTimeRemaining() {
            return timeRemaining;
        }

        public int getRiskLevel() {
            return riskLevel;
        }

        public int getEnemyAlert() {
            return enemyAlert;
        }

        public int getNpcTrustMare() {
            return npcTrustMare;
        }

        public int getSealIntegrity() {
            return sealIntegrity;
        }

        public ConflictResolution getConflictResolution() {
            return conflictResolution;
        }

        public Set<StoryFlag> getFlags() {
            return flags;
        }

        public Set<PreparedFlag> getPreparedFlags() {
            return preparedFlags;
        }

        public Map<String, Set<ClueStatus>> getClueStates() {
            return clueStates;
        }
    }
}
