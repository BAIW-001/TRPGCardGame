package game.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

/** 校验 GameInfo 的 JSON 解析、字段校验以及随包发布的真实配置文件。 */
class GameInfoTest {

    private static final String VALID_JSON = "{\n"
            + "  \"projectName\": \"TRPGCardGame\",\n"
            + "  \"gameTitle\": \"最后一班钟声\",\n"
            + "  \"gameTitleLatin\": \"The Last Bell\",\n"
            + "  \"version\": \"0.1.0\",\n"
            + "  \"stage\": \"Phase 2 - project skeleton\"\n"
            + "}";

    @Test
    void parsesAllFields() {
        GameInfo info = GameInfo.parse(VALID_JSON);

        assertEquals("TRPGCardGame", info.projectName);
        assertEquals("最后一班钟声", info.gameTitle);
        assertEquals("The Last Bell", info.gameTitleLatin);
        assertEquals("0.1.0", info.version);
        assertEquals("Phase 2 - project skeleton", info.stage);
        assertEquals("TRPGCardGame 0.1.0", info.displayName());
    }

    @Test
    void rejectsBlankRequiredField() {
        String jsonWithoutProjectName = "{\"gameTitle\": \"The Last Bell\", \"version\": \"0.1.0\"}";

        IllegalArgumentException error =
                assertThrows(IllegalArgumentException.class, () -> GameInfo.parse(jsonWithoutProjectName));

        assertTrue(error.getMessage().contains("projectName"), error.getMessage());
    }

    @Test
    void rejectsEmptyAndMalformedJson() {
        assertThrows(IllegalArgumentException.class, () -> GameInfo.parse(""));
        assertThrows(IllegalArgumentException.class, () -> GameInfo.parse("   "));
        assertThrows(IllegalArgumentException.class, () -> GameInfo.parse(null));
        assertThrows(IllegalArgumentException.class, () -> GameInfo.parse("{\"projectName\": "));
    }

    /** 验证真正随工程发布的 assets/data/config/game_info.json 可以被解析。 */
    @Test
    void shippedConfigFileIsValid() throws IOException {
        URL resource = getClass().getClassLoader().getResource("data/config/game_info.json");
        assertNotNull(resource, "assets/data/config/game_info.json must be available on the test classpath");

        String json;
        try (InputStream stream = resource.openStream()) {
            json = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        GameInfo info = GameInfo.parse(json);
        assertEquals("TRPGCardGame", info.projectName);
        // 同时验证真实配置文件按 UTF-8 正确解码（中文标题不能变成乱码或被替换）。
        assertEquals("最后一班钟声", info.gameTitle);
        assertEquals("The Last Bell", info.gameTitleLatin);
        assertTrue(info.version.matches("\\d+\\.\\d+\\.\\d+"), "version should be semver-like: " + info.version);
    }
}
