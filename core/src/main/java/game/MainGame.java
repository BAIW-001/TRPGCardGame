package game;

import com.badlogic.gdx.Game;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Screen;

import game.config.GameInfo;
import game.config.StartupOptions;
import game.screen.PlaceholderScreen;

/**
 * 游戏入口（依据 ARCHITECTURE.md 5.1）。
 *
 * <p>职责：加载必要的配置数据、创建初始 Screen、管理应用生命周期，并在退出时释放资源。
 * 该类不负责剧情、战斗与算法决策。
 *
 * <p>当前阶段仅提供工程启动占位界面，尚未实现任何游戏系统。
 */
public class MainGame extends Game {

    private static final String TAG = "MainGame";

    /** 工程基础信息配置，位于 assets/data/config/game_info.json。 */
    public static final String GAME_INFO_PATH = "data/config/game_info.json";

    private final StartupOptions options;
    private GameInfo gameInfo;

    public MainGame() {
        this(StartupOptions.defaults());
    }

    public MainGame(StartupOptions options) {
        this.options = options == null ? StartupOptions.defaults() : options;
    }

    @Override
    public void create() {
        gameInfo = GameInfo.loadFromFile(GAME_INFO_PATH);
        Gdx.app.log(TAG, "loaded game info: " + gameInfo.projectName + " " + gameInfo.version
                + " (\"" + gameInfo.gameTitle + "\")");
        Gdx.app.log(TAG, "desktop window created: " + Gdx.graphics.getWidth() + "x" + Gdx.graphics.getHeight());
        setScreen(new PlaceholderScreen(gameInfo, options));
    }

    public GameInfo getGameInfo() {
        return gameInfo;
    }

    public StartupOptions getStartupOptions() {
        return options;
    }

    @Override
    public void dispose() {
        // Game.dispose() 只隐藏当前 Screen，Screen 自身持有的资源必须显式释放。
        Screen current = getScreen();
        if (current != null) {
            current.dispose();
        }
        super.dispose();
        Gdx.app.log(TAG, "resources released, application exiting");
    }
}
