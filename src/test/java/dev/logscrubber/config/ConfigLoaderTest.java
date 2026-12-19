package dev.logscrubber.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.logscrubber.match.PatternSet;

class ConfigLoaderTest {
    @TempDir
    Path tmp;

    @Test
    void createsDefaultsWhenMissing() {
        ConfigLoader.LoadResult result = ConfigLoader.load(tmp.resolve("config"));
        assertTrue(result.active());
        assertTrue(Files.exists(tmp.resolve("config").resolve(ConfigLoader.FILE_NAME)));
        PatternSet patterns = result.patterns();
        assertTrue(patterns.matches("\t- meteor-client 1.21.11-82"));
        assertTrue(patterns.matches("[Meteor+] Loaded items"));
        assertTrue(patterns.matches("[Wurst] enabled"));
        assertFalse(patterns.matches("[12:00:00] [main/INFO]: [Minecraft] Loaded"));
    }

    @Test
    void malformedJsonDoesNothingAndKeepsFile() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Path file = dir.resolve(ConfigLoader.FILE_NAME);
        Files.writeString(file, "{ broken");

        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertFalse(result.active());
        assertTrue(result.patterns().isEmpty());
        assertFalse(result.warnings().isEmpty());
        assertEquals("{ broken", Files.readString(file));
    }

    @Test
    void emptyOrDisabledConfigDoesNothing() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Path file = dir.resolve(ConfigLoader.FILE_NAME);

        Files.writeString(file, "");
        assertFalse(ConfigLoader.load(dir).active());

        Files.writeString(file, "{\"enabled\":false,\"sources\":[{\"patterns\":[\"Meteor\"]}]}");
        assertFalse(ConfigLoader.load(dir).active());
    }

    @Test
    void sourceOverridesAndInvalidRegex() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(ConfigLoader.FILE_NAME), """
            {
              "caseInsensitive": false,
              "regex": false,
              "sources": [
                {"name": "exact", "patterns": ["Meteor"]},
                {"name": "ci", "caseInsensitive": true, "patterns": ["wurst"]},
                {"name": "rx", "regex": true, "patterns": ["(", "meteor[0-9]+"]},
                {"name": "off", "enabled": false, "patterns": ["LiquidBounce"]}
              ]
            }
            """);

        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertTrue(result.active());
        PatternSet patterns = result.patterns();
        assertTrue(patterns.matches("Meteor"));
        assertFalse(patterns.matches("meteor"));
        assertTrue(patterns.matches("WURST"));
        assertTrue(patterns.matches("meteor123"));
        assertFalse(patterns.matches("LiquidBounce"));
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("invalid regex")));
    }

    @Test
    void noValidPatternsIsInactive() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(ConfigLoader.FILE_NAME), "{\"sources\":[{\"regex\":true,\"patterns\":[\"(\"]}]}");

        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertFalse(result.active());
        assertTrue(result.patterns().isEmpty());
    }
}
