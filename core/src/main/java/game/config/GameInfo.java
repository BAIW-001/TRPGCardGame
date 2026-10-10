package game.config;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Json;
import com.badlogic.gdx.utils.SerializationException;

/**
 * 工程基础信息（来源：assets/data/config/game_info.json）。
 *
 * <p>字段为 public，供 LibGDX Json 直接反序列化。该类是纯数据对象，
 * 可以在不启动图形窗口的情况下解析与校验，便于自动化测试。
 */
public final class GameInfo {

    public String projectName;
    public String gameTitle;
    public String gameTitleLatin;
    public String version;
    public String stage;

    /**
     * 从 JSON 文本解析并校验配置。
     *
     * @throws IllegalArgumentException 文本为空、格式错误或缺少必需字段
     */
    public static GameInfo parse(String json) {
        if (json == null || json.trim().isEmpty()) {
            throw new IllegalArgumentException("game info JSON is empty");
        }

        GameInfo info;
        try {
            info = new Json().fromJson(GameInfo.class, json);
        } catch (SerializationException e) {
            throw new IllegalArgumentException("game info JSON is malformed: " + e.getMessage(), e);
        }
        if (info == null) {
            throw new IllegalArgumentException("game info JSON does not describe an object");
        }

        info.validate();
        return info;
    }

    /**
     * 读取内部资源路径下的配置文件。必须在 LibGDX 应用启动后调用。
     *
     * @param internalPath 相对 assets/ 的路径，例如 data/config/game_info.json
     */
    public static GameInfo loadFromFile(String internalPath) {
        FileHandle handle = Gdx.files.internal(internalPath);
        if (!handle.exists()) {
            throw new IllegalStateException("game info config not found: " + internalPath
                    + " (assets/ 是否在运行工作目录或类路径中？)");
        }
        return parse(handle.readString("UTF-8"));
    }

    private void validate() {
        requireText(projectName, "projectName");
        requireText(gameTitle, "gameTitle");
        requireText(version, "version");
    }

    private static void requireText(String value, String fieldName) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("game info field '" + fieldName + "' must not be blank");
        }
    }

    /** 供界面与日志使用的简短标识，例如 "TRPGCardGame 0.1.0"。 */
    public String displayName() {
        return projectName + " " + version;
    }
}
