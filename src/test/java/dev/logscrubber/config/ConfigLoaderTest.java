package dev.logscrubber.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.logscrubber.clean.Scrubber;
import dev.logscrubber.match.PatternSet;

class ConfigLoaderTest {
    @TempDir
    Path tmp;

    @Test
    void createsDefaultsWhenMissing() {
        ConfigLoader.LoadResult result = ConfigLoader.load(tmp.resolve("config"));

        assertTrue(result.active());
        assertTrue(Files.exists(tmp.resolve("config").resolve(ConfigLoader.FILE_NAME)));
        ScrubConfig config = result.config();
        assertFalse(config.hideSelf);
        assertTrue(config.liveFilter);
        assertFalse(config.redactUserPaths);
        assertFalse(config.redactIdentity);
        assertFalse(config.redactNetwork);
        assertFalse(config.hideHardware);
        assertFalse(config.scrubCrashReports);
        assertTrue(config.stats);
        assertEquals(ScrubConfig.PROFILE_CUSTOM, config.profile);
        assertTrue(config.whitelist.size() == 1);
        PatternSet patterns = result.patterns();
        assertTrue(patterns.matches("\t- meteor-client 1.21.11-82"));
        assertTrue(patterns.matches("[Meteor+] Loaded items"));
        assertTrue(patterns.matches("[Wurst] enabled"));
        assertFalse(patterns.matches("[LogScrubber] shown by default"));
        assertTrue(patterns.matches("Initializing Asteroid"));
        assertTrue(patterns.matches("Box Client inicializado."));
        assertTrue(patterns.matches("from mod fireclient"));
        assertTrue(patterns.matches("[Optix] Vulkan initialized"));
        assertFalse(patterns.matches("[12:00:00] [main/INFO]: [Minecraft] Loaded"));
        assertFalse(result.scrubber().matchesDropRecord("Reference map 'yacl.refmap.json' could not be read"));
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
    void hideSelfIsOffByDefaultAndCanBeEnabledIgnoringCaseSensitivity() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Path file = dir.resolve(ConfigLoader.FILE_NAME);
        Files.writeString(file, "{\"caseInsensitive\":false,\"literal\":[\"Meteor\"]}");

        ConfigLoader.LoadResult defaults = ConfigLoader.load(dir);
        assertTrue(defaults.active());
        assertFalse(defaults.patterns().matches("\t- logscrubber 1.0.0"));
        assertFalse(defaults.patterns().matches("[LogScrubber] cleanup"));

        Files.writeString(file, "{\"caseInsensitive\":false,\"hideSelf\":true,\"literal\":[\"Meteor\"]}");
        ConfigLoader.LoadResult hidden = ConfigLoader.load(dir);
        assertTrue(hidden.active());
        assertTrue(hidden.patterns().matches("\t- logscrubber 1.0.0"));
        assertTrue(hidden.patterns().matches("[LogScrubber] cleanup"));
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
    void profilesSetRedactionToggles() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Path file = dir.resolve(ConfigLoader.FILE_NAME);

        Files.writeString(file, "{\"profile\":\"daily\",\"literal\":[\"Meteor\"]}");
        ConfigLoader.LoadResult daily = ConfigLoader.load(dir);
        assertTrue(daily.active());
        assertTrue(daily.config().redactUserPaths);
        assertTrue(daily.config().redactIdentity);
        assertFalse(daily.config().redactNetwork);
        assertFalse(daily.config().hideHardware);
        Scrubber scrubber = daily.scrubber();
        assertTrue(scrubber.preview("C:\\Users\\ExampleUser\\AppData", 5).get(0).scrubbed().contains("<user>"));

        Files.writeString(file, "{\"profile\":\"support\",\"literal\":[\"Meteor\"]}");
        ConfigLoader.LoadResult support = ConfigLoader.load(dir);
        assertTrue(support.config().redactUserPaths);
        assertTrue(support.config().redactIdentity);
        assertTrue(support.config().redactNetwork);
        assertTrue(support.config().hideHardware);

        Files.writeString(file, "{\"profile\":\"weird\",\"literal\":[\"Meteor\"]}");
        ConfigLoader.LoadResult unknown = ConfigLoader.load(dir);
        assertTrue(unknown.active());
        assertEquals(ScrubConfig.PROFILE_CUSTOM, unknown.config().profile);
        assertFalse(unknown.config().redactUserPaths);
        assertTrue(unknown.warnings().stream().anyMatch(w -> w.contains("unknown profile 'weird'")));
    }

    @Test
    void redactionOnlyConfigIsActiveWithoutDropPatterns() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(ConfigLoader.FILE_NAME),
            "{\"hideSelf\":false,\"literal\":[],\"redactUserPaths\":true}");

        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertTrue(result.active());
        assertTrue(result.patterns().isEmpty());
        assertTrue(result.scrubber().hasRedaction());
    }

    @Test
    void invalidWhitelistRegexWarns() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(ConfigLoader.FILE_NAME),
            "{\"literal\":[\"Meteor\"],\"whitelist\":[\"(\"]}");

        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertTrue(result.active());
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("whitelist: invalid regex")));
    }

    @Test
    void saveRoundTrips() throws Exception {
        Path dir = tmp.resolve("config");
        ScrubConfig config = ScrubConfig.defaults();
        config.hideSelf = false;
        config.caseInsensitive = false;
        config.redactUserPaths = true;
        config.literal = List.of("Meteor");

        ConfigLoader.save(dir, config);
        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertTrue(result.active());
        assertFalse(result.patterns().matches("logscrubber"));
        assertTrue(result.patterns().matches("Meteor"));
        assertFalse(result.patterns().matches("meteor"));
        assertTrue(result.config().redactUserPaths);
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
