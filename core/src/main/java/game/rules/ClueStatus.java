package game.rules;

/**
 * 线索状态（STORY_DESIGN.md 5.2 / docs/story/04_CLUE_LEDGER.md）。
 */
public enum ClueStatus {
    FOUND("found"),
    UNDERSTOOD("understood"),
    VERIFIED("verified"),
    USED("used");

    private final String id;

    ClueStatus(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }
}
