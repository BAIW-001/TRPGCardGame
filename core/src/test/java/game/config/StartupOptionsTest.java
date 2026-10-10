package game.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 校验启动参数解析。 */
class StartupOptionsTest {

    @Test
    void defaultsToNormalLaunch() {
        StartupOptions options = StartupOptions.fromArgs();

        assertFalse(options.isSmokeTest());
        assertEquals(StartupOptions.DEFAULT_SMOKE_TEST_SECONDS, options.getSmokeTestSeconds());
    }

    @Test
    void parsesSmokeTestFlag() {
        assertTrue(StartupOptions.fromArgs("--smoke-test").isSmokeTest());
    }

    @Test
    void parsesSmokeTestSecondsAndImpliesSmokeTest() {
        StartupOptions options = StartupOptions.fromArgs("--smoke-test-seconds=1.5");

        assertTrue(options.isSmokeTest());
        assertEquals(1.5f, options.getSmokeTestSeconds());
    }

    @Test
    void ignoresUnknownAndNullArguments() {
        StartupOptions options = StartupOptions.fromArgs("--something-else", null, "--smoke-test");

        assertTrue(options.isSmokeTest());
    }

    @Test
    void rejectsInvalidSeconds() {
        assertThrows(IllegalArgumentException.class, () -> StartupOptions.fromArgs("--smoke-test-seconds=abc"));
        assertThrows(IllegalArgumentException.class, () -> StartupOptions.fromArgs("--smoke-test-seconds=0"));
        assertThrows(IllegalArgumentException.class, () -> StartupOptions.fromArgs("--smoke-test-seconds=-1"));
    }
}
