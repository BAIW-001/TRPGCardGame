package game.config;

/**
 * 启动参数。
 *
 * <p>当前阶段只包含工程启停验证所需的参数（{@code --smoke-test}），
 * 用于在无人值守的情况下验证窗口可以创建并正常关闭。该类不参与游戏规则。
 */
public final class StartupOptions {

    /** 启动后自动关闭窗口，用于工程启动验证。 */
    public static final String SMOKE_TEST_ARG = "--smoke-test";

    /** 与 {@link #SMOKE_TEST_ARG} 配合使用，指定自动关闭前的运行秒数。 */
    public static final String SMOKE_TEST_SECONDS_PREFIX = "--smoke-test-seconds=";

    public static final float DEFAULT_SMOKE_TEST_SECONDS = 3f;

    private final boolean smokeTest;
    private final float smokeTestSeconds;

    private StartupOptions(boolean smokeTest, float smokeTestSeconds) {
        this.smokeTest = smokeTest;
        this.smokeTestSeconds = smokeTestSeconds;
    }

    public static StartupOptions defaults() {
        return new StartupOptions(false, DEFAULT_SMOKE_TEST_SECONDS);
    }

    /**
     * 解析命令行参数。未识别的参数被忽略，取值非法的参数直接抛错，避免静默使用错误配置。
     *
     * @throws IllegalArgumentException 秒数参数不是正数
     */
    public static StartupOptions fromArgs(String... args) {
        boolean smokeTest = false;
        float smokeTestSeconds = DEFAULT_SMOKE_TEST_SECONDS;

        if (args != null) {
            for (String arg : args) {
                if (arg == null) {
                    continue;
                }
                if (SMOKE_TEST_ARG.equals(arg)) {
                    smokeTest = true;
                } else if (arg.startsWith(SMOKE_TEST_SECONDS_PREFIX)) {
                    String raw = arg.substring(SMOKE_TEST_SECONDS_PREFIX.length());
                    smokeTestSeconds = parsePositiveSeconds(raw);
                    smokeTest = true;
                }
            }
        }

        return new StartupOptions(smokeTest, smokeTestSeconds);
    }

    private static float parsePositiveSeconds(String raw) {
        float seconds;
        try {
            seconds = Float.parseFloat(raw);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                    SMOKE_TEST_SECONDS_PREFIX + " expects a number of seconds, got: " + raw, e);
        }
        if (!(seconds > 0f)) {
            throw new IllegalArgumentException(
                    SMOKE_TEST_SECONDS_PREFIX + " expects a positive number, got: " + raw);
        }
        return seconds;
    }

    public boolean isSmokeTest() {
        return smokeTest;
    }

    public float getSmokeTestSeconds() {
        return smokeTestSeconds;
    }
}
