package game.lwjgl3;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;

import game.MainGame;
import game.config.StartupOptions;

/**
 * Windows 桌面端启动入口（依据 ARCHITECTURE.md 4.5「启动平台层」）。
 *
 * <p>仅负责创建窗口、设置桌面端参数并启动应用，不包含任何游戏规则。
 */
public final class Lwjgl3Launcher {

    private static final String WINDOW_TITLE = "TRPGCardGame - The Last Bell";
    private static final int WINDOW_WIDTH = 1280;
    private static final int WINDOW_HEIGHT = 720;
    private static final int FOREGROUND_FPS = 60;

    private Lwjgl3Launcher() {
    }

    public static void main(String[] args) {
        StartupOptions options = StartupOptions.fromArgs(args);
        new Lwjgl3Application(new MainGame(options), createConfiguration(options));
    }

    private static Lwjgl3ApplicationConfiguration createConfiguration(StartupOptions options) {
        Lwjgl3ApplicationConfiguration configuration = new Lwjgl3ApplicationConfiguration();
        configuration.setTitle(WINDOW_TITLE);
        configuration.setWindowedMode(WINDOW_WIDTH, WINDOW_HEIGHT);
        configuration.setResizable(true);
        configuration.useVsync(true);
        configuration.setForegroundFPS(FOREGROUND_FPS);
        if (options.isSmokeTest()) {
            // 自动验证运行时不需要音频设备，避免在无音频设备环境中因音频初始化而失败。
            configuration.disableAudio(true);
        }
        return configuration;
    }
}
