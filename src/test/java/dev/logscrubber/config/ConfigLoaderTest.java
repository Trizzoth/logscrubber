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
        assertEquals("en_us", config.language);
        assertTrue(config.whitelist.size() == 1);
        assertTrue(config.hiddenMods.contains("opsec"));
        assertTrue(config.hiddenMods.contains("exploitpreventer"));
        assertTrue(config.hiddenMods.contains("ui_utils"));
        assertTrue(config.hiddenMods.contains("minescript"));
        assertTrue(config.hiddenMods.contains("donutah"));
        assertTrue(config.literal.contains("Failed to load system font"));
        assertTrue(config.regex.contains("Found \\d+ font families\\."));
        assertTrue(result.scrubber().matchesHiddenMod("OpSec v1.1.7.1 - Privacy protection for Minecraft"));
        assertTrue(result.scrubber().matchesHiddenMod("Error loading class: net/minescript/common/Minescript"));
        assertTrue(result.scrubber().matchesHiddenMod("[OpSec] Loaded config - spoofAsVanilla: false"));
        PatternSet patterns = result.scrubber().patterns();
        assertTrue(patterns.matches("\t- meteor-client 1.21.11-82"));
        assertTrue(patterns.matches("[Meteor+] Loaded items"));
        assertTrue(patterns.matches("[Wurst] enabled"));
        assertFalse(patterns.matches("[LogScrubber] shown by default"));
        assertTrue(patterns.matches("Initializing Asteroid"));
        assertTrue(patterns.matches("[AUTISM Client] enabled"));
        assertTrue(patterns.matches("Box Client inicializado."));
        assertTrue(patterns.matches("from mod fireclient"));
        assertTrue(patterns.matches("[Optix] Vulkan initialized"));
        assertTrue(patterns.matches("Protecting against: TrackPack, Key Resolution Exploit, Client Fingerprinting"));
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
        assertTrue(result.scrubber().patterns().isEmpty());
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
        PatternSet patterns = result.scrubber().patterns();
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
        assertFalse(defaults.scrubber().patterns().matches("\t- logscrubber 1.0.0"));
        assertFalse(defaults.scrubber().patterns().matches("[LogScrubber] cleanup"));

        Files.writeString(file, "{\"caseInsensitive\":false,\"hideSelf\":true,\"literal\":[\"Meteor\"]}");
        ConfigLoader.LoadResult hidden = ConfigLoader.load(dir);
        assertTrue(hidden.active());
        assertTrue(hidden.scrubber().patterns().matches("\t- logscrubber 1.0.0"));
        assertTrue(hidden.scrubber().patterns().matches("[LogScrubber] cleanup"));
    }

    @Test
    void unknownFieldsWarnButKeepWorking() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(ConfigLoader.FILE_NAME),
            "{\"hideSelf\":false,\"literal\":[\"Meteor\"],\"regexp\":[\"x\"]}");

        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertTrue(result.active());
        assertTrue(result.scrubber().patterns().matches("Meteor"));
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

        assertFalse(daily.config().scrubCrashReports);
        assertFalse(daily.config().hideSelf);

        Files.writeString(file, "{\"profile\":\"privacy\",\"literal\":[\"Meteor\"]}");
        ConfigLoader.LoadResult privacy = ConfigLoader.load(dir);
        assertEquals(ScrubConfig.PROFILE_PRIVACY, privacy.config().profile);
        assertTrue(privacy.config().redactUserPaths);
        assertTrue(privacy.config().redactIdentity);
        assertTrue(privacy.config().redactNetwork);
        assertTrue(privacy.config().hideHardware);
        assertTrue(privacy.config().scrubCrashReports);
        assertFalse(privacy.config().hideSelf);

        Files.writeString(file, "{\"profile\":\"support\",\"literal\":[\"Meteor\"]}");
        ConfigLoader.LoadResult legacy = ConfigLoader.load(dir);
        assertEquals(ScrubConfig.PROFILE_PRIVACY, legacy.config().profile);
        assertTrue(legacy.config().redactNetwork);

        Files.writeString(file, "{\"profile\":\"ghost\",\"literal\":[\"Meteor\"]}");
        ConfigLoader.LoadResult ghost = ConfigLoader.load(dir);
        assertEquals(ScrubConfig.PROFILE_GHOST, ghost.config().profile);
        assertTrue(ghost.config().hideSelf);
        assertTrue(ghost.config().liveFilter);
        assertTrue(ghost.config().stats);
        assertTrue(ghost.config().scrubCrashReports);
        assertFalse(ghost.config().redactUserPaths);
        assertFalse(ghost.config().redactIdentity);
        assertFalse(ghost.config().redactNetwork);
        assertFalse(ghost.config().hideHardware);

        Files.writeString(file, "{\"profile\":\"default\",\"literal\":[\"Meteor\"],\"redactNetwork\":true,\"hideSelf\":true}");
        ConfigLoader.LoadResult defaults = ConfigLoader.load(dir);
        assertEquals(ScrubConfig.PROFILE_DEFAULT, defaults.config().profile);
        assertFalse(defaults.config().redactNetwork);
        assertFalse(defaults.config().hideSelf);
        assertTrue(defaults.config().liveFilter);
        assertFalse(defaults.config().scrubCrashReports);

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
            "{\"configVersion\":4,\"hideSelf\":false,\"literal\":[],\"regex\":[],\"redactUserPaths\":true}");

        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertTrue(result.active());
        assertTrue(result.scrubber().patterns().isEmpty());
        assertTrue(result.scrubber().hasRedaction());
    }

    @Test
    void hiddenModsAloneActivateAndDropSelectedModLines() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(ConfigLoader.FILE_NAME),
            "{\"hideSelf\":false,\"literal\":[],\"hiddenMods\":[\"opsec\",\"fabric-api\"]}");

        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertTrue(result.active());
        assertTrue(result.scrubber().matchesHiddenMod("[OpSec] Loaded config"));
        assertTrue(result.scrubber().matchesHiddenMod("\t- opsec 1.1.7.1"));
        assertTrue(result.scrubber().matchesHiddenMod("Fabric API loaded"));
        assertTrue(result.scrubber().matchesHiddenMod("\t- fabric-api 0.141.4"));
        assertFalse(result.scrubber().matchesHiddenMod("\t- sodium 0.8.14"));
        assertTrue(result.scrubber().matchesDropRecord("[Render thread/INFO]: [OpSec] Loaded config"));
        assertFalse(result.scrubber().matchesDropRecord("[Render thread/INFO]: sodium loaded"));
    }

    @Test
    void hiddenModsCanMatchDisplayNamesFromResolver() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(ConfigLoader.FILE_NAME),
            "{\"hideSelf\":false,\"literal\":[],\"hiddenMods\":[\"yacl\"]}");

        ConfigLoader.LoadResult plain = ConfigLoader.load(dir);
        assertTrue(plain.active());
        assertFalse(plain.scrubber().matchesHiddenMod("YetAnotherConfigLib loaded"));

        ConfigLoader.LoadResult resolved = ConfigLoader.load(dir,
            id -> "yacl".equals(id) ? "YetAnotherConfigLib" : null);
        assertTrue(resolved.active());
        assertTrue(resolved.scrubber().matchesHiddenMod("YetAnotherConfigLib loaded"));
        assertTrue(resolved.scrubber().matchesHiddenMod("yacl loaded"));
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
        assertFalse(result.scrubber().patterns().matches("logscrubber"));
        assertTrue(result.scrubber().patterns().matches("Meteor"));
        assertFalse(result.scrubber().patterns().matches("meteor"));
        assertTrue(result.config().redactUserPaths);
    }

    @Test
    void oldConfigWithoutVersionGetsDefaultHiddenModsMerged() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(ConfigLoader.FILE_NAME),
            "{\"hideSelf\":false,\"literal\":[],\"hiddenMods\":[\"my-mod\"]}");

        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertTrue(result.active());
        assertEquals(ScrubConfig.CURRENT_CONFIG_VERSION, result.config().configVersion);
        assertTrue(result.config().hiddenMods.contains("my-mod"));
        assertTrue(result.config().hiddenMods.contains("opsec"));
        assertTrue(result.config().hiddenMods.contains("exploitpreventer"));
        assertTrue(result.config().hiddenMods.contains("streak-addon"));
        assertTrue(result.config().literal.contains("nether-pathfinder"));
        assertTrue(result.config().literal.contains("Failed to load system font"));
        assertTrue(result.scrubber().matchesHiddenMod("OpSec v1.1.7.1"));
        assertTrue(result.config().regex.contains("\\]: Saving$"));
    }

    @Test
    void version2ConfigGetsCurrentDefaultsMergedOnce() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Path file = dir.resolve(ConfigLoader.FILE_NAME);
        Files.writeString(file,
            "{\"configVersion\":2,\"literal\":[\"Custom\"],\"regex\":[\"CustomRegex\"],\"hiddenMods\":[\"my-mod\"]}");

        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertEquals(4, result.config().configVersion);
        assertTrue(result.config().hiddenMods.contains("my-mod"));
        assertTrue(result.config().hiddenMods.contains("streak-addon"));
        assertTrue(result.config().hiddenMods.contains("exploit-addon-public"));
        assertTrue(result.config().hiddenMods.contains("glazed"));
        assertTrue(result.config().hiddenMods.contains("minescript"));
        assertTrue(result.config().hiddenMods.contains("donutah"));
        assertTrue(result.config().literal.contains("Custom"));
        assertTrue(result.config().literal.contains("nether-pathfinder"));
        assertTrue(result.config().literal.contains("PantsMod"));
        assertTrue(result.config().literal.contains("Reflections took"));
        assertTrue(result.config().literal.contains("saving seeds..."));
        assertTrue(result.config().regex.contains("CustomRegex"));
        assertTrue(result.config().regex.contains("Latest version: \\S+ Current version: \\S+"));
    }

    @Test
    void version3ConfigGetsV4DefaultsMergedOnce() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Path file = dir.resolve(ConfigLoader.FILE_NAME);
        Files.writeString(file,
            "{\"configVersion\":3,\"literal\":[\"Custom\"],\"hiddenMods\":[\"my-mod\"],\"regex\":[]}");

        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertEquals(4, result.config().configVersion);
        assertTrue(result.config().hiddenMods.contains("my-mod"));
        assertTrue(result.config().hiddenMods.contains("minescript"));
        assertTrue(result.config().hiddenMods.contains("donutah"));
        assertTrue(result.config().literal.contains("Registering HUD text presets..."));
        assertTrue(result.config().regex.stream().anyMatch(r -> r.contains("Loading$")));
    }

    @Test
    void unknownFieldsSurviveSave() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Path file = dir.resolve(ConfigLoader.FILE_NAME);
        Files.writeString(file, """
            {
              "configVersion": 4,
              "note": "keep me",
              "nested": {"a": 1},
              "enabled": true,
              "literal": ["Meteor"]
            }
            """);

        ConfigLoader.LoadResult result = ConfigLoader.load(dir);
        assertTrue(result.active());
        result.config().literal = List.of("Wurst");
        ConfigLoader.save(dir, result.config());

        com.google.gson.JsonObject saved = com.google.gson.JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        assertEquals("keep me", saved.get("note").getAsString());
        assertEquals(1, saved.getAsJsonObject("nested").get("a").getAsInt());
        assertTrue(saved.getAsJsonArray("literal").toString().contains("Wurst"));
    }

    @Test
    void noValidPatternsAndNoHideSelfIsInactive() throws Exception {
        Path dir = tmp.resolve("config");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(ConfigLoader.FILE_NAME),
            "{\"configVersion\":4,\"hideSelf\":false,\"hiddenMods\":[],\"literal\":[],\"regex\":[\"(\"]}");

        ConfigLoader.LoadResult result = ConfigLoader.load(dir);

        assertFalse(result.active());
        assertTrue(result.scrubber().patterns().isEmpty());
    }
}
