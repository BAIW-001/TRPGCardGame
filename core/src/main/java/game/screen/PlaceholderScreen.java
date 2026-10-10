package game.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.Version;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;

import game.MainGame;
import game.config.GameInfo;
import game.config.StartupOptions;

/**
 * 工程启动占位界面（阶段 2 验证用）。
 *
 * <p>用途：验证桌面窗口可以创建、Scene2D 可以渲染、输入事件可以响应、资源可以释放。
 * 该界面不包含任何游戏功能，不能被视为游戏正式界面。
 *
 * <p>实现说明：本界面使用 LibGDX 内置位图字体（仅包含西文字形），
 * 因此界面文本使用英文；中文标题目前只写入日志。中文界面字体属于后续任务。
 */
public class PlaceholderScreen extends ScreenAdapter {

    private static final String TAG = "PlaceholderScreen";
    private static final float WORLD_WIDTH = 1280f;
    private static final float WORLD_HEIGHT = 720f;
    private static final float TEXT_COLUMN_WIDTH = 1000f;

    private final Stage stage;
    private final BitmapFont titleFont;
    private final BitmapFont bodyFont;
    private final Texture whitePixel;
    private final StartupOptions options;

    private float elapsedSeconds;
    private boolean exitRequested;

    public PlaceholderScreen(GameInfo gameInfo, StartupOptions options) {
        this.options = options == null ? StartupOptions.defaults() : options;

        this.whitePixel = createWhitePixel();
        this.titleFont = new BitmapFont();
        this.titleFont.getData().setScale(2f);
        this.bodyFont = new BitmapFont();

        this.stage = new Stage(new FitViewport(WORLD_WIDTH, WORLD_HEIGHT));
        buildUi(gameInfo);
    }

    private void buildUi(GameInfo gameInfo) {
        Label.LabelStyle titleStyle = new Label.LabelStyle(titleFont, Color.valueOf("e8e2d0"));
        Label.LabelStyle bodyStyle = new Label.LabelStyle(bodyFont, Color.valueOf("b9c2cc"));
        Label.LabelStyle weakStyle = new Label.LabelStyle(bodyFont, Color.valueOf("7f8a97"));

        Table root = new Table();
        root.setFillParent(true);
        root.top();
        root.padTop(70f);
        root.defaults().pad(8f);

        root.add(centeredLabel(gameInfo.projectName, titleStyle, TEXT_COLUMN_WIDTH)).width(TEXT_COLUMN_WIDTH);
        root.row();
        root.add(centeredLabel(gameInfo.gameTitleLatin + "  (" + gameInfo.displayName() + ")", bodyStyle,
                TEXT_COLUMN_WIDTH)).width(TEXT_COLUMN_WIDTH);
        root.row();
        root.add(centeredLabel("Phase: " + gameInfo.stage, weakStyle, TEXT_COLUMN_WIDTH)).width(TEXT_COLUMN_WIDTH);
        root.row();
        root.add(wrappedLabel("Project bootstrap placeholder - this is NOT the final game UI. "
                + "No story, combat, save, audio or algorithm systems are implemented yet.",
                bodyStyle)).width(TEXT_COLUMN_WIDTH);
        root.row();
        root.add(wrappedLabel("Runtime: Java " + System.getProperty("java.version")
                + " / LibGDX " + Version.VERSION + " / Scene2D", bodyStyle)).width(TEXT_COLUMN_WIDTH);
        root.row();
        root.add(wrappedLabel("Config loaded from assets/" + MainGame.GAME_INFO_PATH, weakStyle))
                .width(TEXT_COLUMN_WIDTH);
        root.row();
        root.add(wrappedLabel("Known limitation: the built-in bitmap font has no CJK glyphs, so the Chinese "
                + "title is only written to the console until an open-licensed CJK font is added.", weakStyle))
                .width(TEXT_COLUMN_WIDTH);
        root.row();
        root.add(createExitButton(bodyStyle)).width(220f).height(52f).padTop(30f);
        root.row();
        root.add(centeredLabel("Press ESC or click Exit to close the window", weakStyle, TEXT_COLUMN_WIDTH))
                .width(TEXT_COLUMN_WIDTH);

        stage.addActor(root);
    }

    private Label centeredLabel(String text, Label.LabelStyle style, float width) {
        Label label = new Label(text, style);
        label.setAlignment(Align.center);
        label.setWidth(width);
        return label;
    }

    private Label wrappedLabel(String text, Label.LabelStyle style) {
        Label label = new Label(text, style);
        label.setWrap(true);
        label.setAlignment(Align.center);
        return label;
    }

    private TextButton createExitButton(Label.LabelStyle bodyStyle) {
        TextButton.TextButtonStyle buttonStyle = new TextButton.TextButtonStyle();
        buttonStyle.font = bodyStyle.font;
        buttonStyle.fontColor = bodyStyle.fontColor;
        buttonStyle.up = tintedDrawable(new Color(0.20f, 0.24f, 0.32f, 1f));
        buttonStyle.over = tintedDrawable(new Color(0.28f, 0.33f, 0.43f, 1f));
        buttonStyle.down = tintedDrawable(new Color(0.14f, 0.17f, 0.23f, 1f));

        TextButton exitButton = new TextButton("Exit", buttonStyle);
        exitButton.pad(10f, 28f, 10f, 28f);
        exitButton.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                requestExit("exit button clicked");
            }
        });
        return exitButton;
    }

    /** 用一张 1x1 白色纹理生成可拉伸的纯色 Drawable，避免为占位界面引入皮肤资源。 */
    private Drawable tintedDrawable(Color tint) {
        return new TextureRegionDrawable(new TextureRegion(whitePixel)).tint(tint);
    }

    private static Texture createWhitePixel() {
        Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixmap.setColor(Color.WHITE);
        pixmap.fill();
        Texture texture = new Texture(pixmap);
        pixmap.dispose();
        return texture;
    }

    private void requestExit(String reason) {
        if (exitRequested) {
            return;
        }
        exitRequested = true;
        Gdx.app.log(TAG, "exit requested (" + reason + ")");
        Gdx.app.exit();
    }

    @Override
    public void show() {
        Gdx.input.setInputProcessor(stage);
    }

    @Override
    public void hide() {
        Gdx.input.setInputProcessor(null);
    }

    @Override
    public void render(float delta) {
        elapsedSeconds += delta;

        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            requestExit("ESC pressed");
        }
        finishSmokeTestIfDue();

        ScreenUtils.clear(0.06f, 0.07f, 0.09f, 1f);
        stage.act(delta);
        stage.draw();
    }

    /** 仅在 --smoke-test 下生效：等待指定秒数后主动关闭窗口，用于验证启动与退出流程。 */
    private void finishSmokeTestIfDue() {
        if (!options.isSmokeTest() || elapsedSeconds < options.getSmokeTestSeconds()) {
            return;
        }
        requestExit("smoke test completed after " + elapsedSeconds + "s");
    }

    @Override
    public void resize(int width, int height) {
        stage.getViewport().update(width, height, true);
    }

    @Override
    public void dispose() {
        stage.dispose();
        titleFont.dispose();
        bodyFont.dispose();
        whitePixel.dispose();
    }
}
