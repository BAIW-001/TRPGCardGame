package game.rules;

/**
 * 第一章的四项核心属性（GAME_DESIGN.md 3.1）。
 *
 * <p>枚举常量使用英文标识，中文展示名集中保存在这里，避免在规则代码中散落字符串。
 */
public enum Ability {
    PERCEPTION("察觉"),
    PERSUASION("交涉"),
    KNOWLEDGE("学识"),
    MECHANICS("机械");

    private final String displayName;

    Ability(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
