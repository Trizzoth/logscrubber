package dev.logscrubber.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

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
        assertTrue(patterns.matches("[LogScrubber] hidden by default"));
        assertTrue(patterns.matches("Initializing Asteroid"));
        assertTrue(patterns.matches("Box Client inicializado."));
        assertTrue(patterns.matches("from mod fireclient"));
        assertTrue(patterns.matches("[Optix] Vulkan initialized"));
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

        Files.writeString(file, "{\"enabled\":false,\"literal\":[\"Meteor\"]}");
        assertFalse(ConfigLoader.load(dir).active());
    }

    @Test
    void literalRegexAndInvalidRegex() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(ConfigLoader.FILE_NAME), """
            {
              "caseInsensitive": false,
              "hideSelf": false,
              "literal": ["Meteor", "a.b", ""],
              "regex": ["meteor[0-9]+", "("]
            }
            """);

        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertTrue(result.active());
        PatternSet patterns = result.patterns();
        assertTrue(patterns.matches("Meteor"));
        assertFalse(patterns.matches("meteor"));
        assertTrue(patterns.matches("a.b"));
        assertFalse(patterns.matches("axb"));
        assertTrue(patterns.matches("meteor123"));
        assertFalse(patterns.matches("LogScrubber"));
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("invalid regex")));
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("empty pattern")));
    }

    @Test
    void hideSelfIsOnByDefaultAndIgnoresCaseSensitivity() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(ConfigLoader.FILE_NAME), "{\"caseInsensitive\":false,\"literal\":[\"Meteor\"]}");

        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertTrue(result.active());
        assertTrue(result.patterns().matches("\t- logscrubber 1.0.0"));
        assertTrue(result.patterns().matches("[LogScrubber] cleanup"));
    }

    @Test
    void unknownFieldsWarnButKeepWorking() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(ConfigLoader.FILE_NAME),
            "{\"hideSelf\":false,\"literal\":[\"Meteor\"],\"regexp\":[\"x\"]}");

        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertTrue(result.active());
        assertTrue(result.patterns().matches("Meteor"));
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("unknown config field 'regexp'")));
    }

    @Test
    void nonObjectJsonIsRejectedWithoutOverwrite() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Path file = dir.resolve(ConfigLoader.FILE_NAME);
        Files.writeString(file, "[\"Meteor\"]");

        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertFalse(result.active());
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("must be a JSON object")));
        assertEquals("[\"Meteor\"]", Files.readString(file));
    }

    @Test
    void acceptsUtf8Bom() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(ConfigLoader.FILE_NAME),
            "\ufeff{\"literal\":[\"Meteor\"],\"hideSelf\":false}");

        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertTrue(result.active(), () -> "warnings=" + result.warnings());
    }

    @Test
    void saveRoundTrips() throws Exception {
        Path dir = tmp.resolve("config");
        ScrubConfig config = ScrubConfig.defaults();
        config.hideSelf = false;
        config.caseInsensitive = false;
        config.literal = List.of("Meteor");

        ConfigLoader.save(dir, config);
        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertTrue(result.active());
        assertFalse(result.patterns().matches("logscrubber"));
        assertTrue(result.patterns().matches("Meteor"));
        assertFalse(result.patterns().matches("meteor"));
    }

    @Test
    void noValidPatternsAndNoHideSelfIsInactive() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(ConfigLoader.FILE_NAME), "{\"hideSelf\":false,\"literal\":[],\"regex\":[\"(\"]}");

        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertFalse(result.active());
        assertTrue(result.patterns().isEmpty());
    }
}
