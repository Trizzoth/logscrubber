package dev.logscrubber.clean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.logscrubber.config.ScrubConfig;

class ScrubberTest {
    private static Scrubber compile(ScrubConfig config) {
        return Scrubber.compile(config, null);
    }

    private static ScrubConfig base() {
        ScrubConfig config = new ScrubConfig();
        config.hideSelf = false;
        config.literal = List.of();
        config.regex = List.of();
        config.whitelist = List.of();
        return config;
    }

    private static String redactOne(String line, java.util.function.Consumer<ScrubConfig> setup) {
        ScrubConfig config = base();
        setup.accept(config);
        return compile(config).redactBody(line, null).text();
    }

    @Test
    void redactsWindowsUserPathsAndShortNames() {
        assertEquals("C:\\Users\\<user>\\AppData\\Roaming\\PrismLauncher",
            redactOne("C:\\Users\\ExampleUser\\AppData\\Roaming\\PrismLauncher", c -> c.redactUserPaths = true));
        assertEquals("file:/C:/Users/<user>/foo/bar.jar",
            redactOne("file:/C:/Users/ExampleUser/foo/bar.jar", c -> c.redactUserPaths = true));
        assertEquals("C:\\Users\\<user>\\AppData",
            redactOne("C:\\Users\\EXAMPLE~1\\AppData", c -> c.redactUserPaths = true));
        assertEquals("path <user>\\file", redactOne("path EXAMPLE~1\\file", c -> c.redactUserPaths = true));
    }

    @Test
    void redactsIdentityNickUuidSessionAndVoicechatLines() {
        java.util.function.Consumer<ScrubConfig> identity = c -> c.redactIdentity = true;
        assertEquals("[12:00:00] [Render thread/INFO]: Setting user: <player>",
            redactOne("[12:00:00] [Render thread/INFO]: Setting user: Alex", identity));
        assertEquals("You are logged in as <player>",
            redactOne("You are logged in as Alex", identity));
        assertEquals("session name: <session>",
            redactOne("session name: secret-session", identity));
        assertEquals("[voicechat] Connecting to voice chat server: '<uuid>.ipv4.example.net:24454'",
            redactOne("[voicechat] Connecting to voice chat server: '11111111-1111-4111-8111-111111111111.ipv4.example.net:24454'",
                identity));
        assertEquals("[voicechat] Creating audio channel <uuid>",
            redactOne("[voicechat] Creating audio channel 22222222-2222-4222-8222-222222222222", identity));
        assertEquals("[voicechat] Player name: <player>",
            redactOne("[voicechat] Player name: Alex", identity));
    }

    @Test
    void redactsNetworkIpsPortsUrlsAndModApisWithoutTouchingVersions() {
        java.util.function.Consumer<ScrubConfig> network = c -> c.redactNetwork = true;
        assertEquals("[voicechat] Connecting to voice chat server: '<ip>:<port>'",
            redactOne("[voicechat] Connecting to voice chat server: '198.51.100.23:20001'", network));
        assertEquals("[voicechat] Connecting to voice chat server: '<host>:<port>'",
            redactOne("[voicechat] Connecting to voice chat server: '11111111-1111-4111-8111-111111111111.ipv4.voice.example.net:24454'",
                network));
        assertEquals("[12:00:00] [main/INFO]: keep",
            redactOne("[12:00:00] [main/INFO]: keep", network));
        assertEquals("Environment: Environment[sessionHost=<url>, servicesHost=<url>, profilesHost=<url>, name=PROD]",
            redactOne("Environment: Environment[sessionHost=https://sessionserver.mojang.com, servicesHost=https://api.minecraftservices.com, profilesHost=https://api.mojang.com, name=PROD]",
                network));
        assertEquals("Started resource pack server on localhost:<port>",
            redactOne("Started resource pack server on localhost:54321", network));
        assertEquals("Bound to <ip>:<port>",
            redactOne("Bound to 127.0.0.1:8080", network));
        assertEquals("Failed to connect to <ip>",
            redactOne("Failed to connect to 203.0.113.9", network));
        assertEquals("Listening on port <port>",
            redactOne("Listening on port 25565", network));
        assertEquals("Checking mod API at <url>",
            redactOne("Checking mod API at https://api.example.com/v1/status", network));
        assertEquals("Checking mod API at <host>/v1/status",
            redactOne("Checking mod API at api.example.com/v1/status", network));
        assertEquals("\t- legendarytooltips 1.6.0.1",
            redactOne("\t- legendarytooltips 1.6.0.1", network));
        assertEquals("[main/INFO]: mod version 5.2.11.1+mc",
            redactOne("[main/INFO]: mod version 5.2.11.1+mc", network));
        assertEquals("[main/INFO]: OpenGL Version: 3.3.0 Core Profile Context 30.0.1000.2000",
            redactOne("[main/INFO]: OpenGL Version: 3.3.0 Core Profile Context 30.0.1000.2000", network));
        assertEquals("\tat knot//net.fabricmc.loader.impl.launch.knot.KnotClient.main(KnotClient.java:475)",
            redactOne("\tat knot//net.fabricmc.loader.impl.launch.knot.KnotClient.main(KnotClient.java:475)", network));
        assertEquals("\tat net.minecraft.server.MinecraftServer.tick(MinecraftServer.java:20)",
            redactOne("\tat net.minecraft.server.MinecraftServer.tick(MinecraftServer.java:20)", network));
        assertEquals("Caused by: java.lang.IllegalStateException: secret <ip>:<port>",
            redactOne("Caused by: java.lang.IllegalStateException: secret 203.0.113.9:25565", network));
    }

    @Test
    void hidesHardwareAudioDriverAndOpenglDetails() {
        java.util.function.Consumer<ScrubConfig> hardware = c -> c.hideHardware = true;
        String adapter = "[11:20:32] [main/INFO]: Found graphics adapter: AdapterInfo{vendor=AMD, description='AMD Example GPU', adapterType=0x0000230B, openglIcdFilePath='C:\\Windows\\System32\\DriverStore\\FileRepository\\u0000000.inf_amd64_0000000000000000\\B000000\\example_gpu.dll', openglIcdVersion=30.0.1000.2000}";
        String redactedAdapter = redactOne(adapter, hardware);
        assertTrue(redactedAdapter.contains("description='<gpu>'"));
        assertTrue(redactedAdapter.contains("openglIcdFilePath='<icd>'"));
        assertTrue(redactedAdapter.contains("openglIcdVersion=<version>"));
        assertFalse(redactedAdapter.contains("AMD Example GPU"));
        assertFalse(redactedAdapter.contains("example_gpu.dll"));
        assertEquals("[11:20:51] [Render thread/INFO]: OpenGL Renderer: <hardware>",
            redactOne("[11:20:51] [Render thread/INFO]: OpenGL Renderer: AMD Example GPU", hardware));
        assertEquals("[11:20:51] [Render thread/INFO]: OpenGL Version: <hardware>",
            redactOne("[11:20:51] [Render thread/INFO]: OpenGL Version: 3.3.0 Core Profile Context 30.0.1000.2000", hardware));
        assertEquals("[11:20:56] [Render thread/INFO]: OpenAL initialized on device <audio-device>",
            redactOne("[11:20:56] [Render thread/INFO]: OpenAL initialized on device OpenAL Soft on Example Headset (Wireless)",
                hardware));
        assertEquals("[voicechat] Failed to open audio device '<audio-device>', falling back to default",
            redactOne("[voicechat] Failed to open audio device 'OpenAL Soft on Example USB Headset', falling back to default",
                hardware));
        assertEquals("[voicechat] Failed to open microphone '<audio-device>', falling back to default microphone",
            redactOne("[voicechat] Failed to open microphone 'Example Headset Mono', falling back to default microphone",
                hardware));
        assertEquals("[main/INFO]: Initializing ImmediatelyFast 1.14.3+1.21.11 on <gpu> with OpenGL <opengl>",
            redactOne("[main/INFO]: Initializing ImmediatelyFast 1.14.3+1.21.11 on AMD Example GPU (ATI Technologies Inc.) with OpenGL 3.3.0 Core Profile Context 30.0.1000.2000",
                hardware));
    }

    @Test
    void whitelistBlocksDropButRedactionStillAppliesAndSelfStillHides() {
        ScrubConfig config = base();
        config.hideSelf = true;
        config.literal = List.of("Meteor");
        config.whitelist = List.of("Reference map .* could not be read", "logscrubber");
        config.redactUserPaths = true;
        Scrubber scrubber = compile(config);

        String mixin = "[main/WARN]: Reference map 'x.refmap.json' could not be read from C:\\Users\\ExampleUser\\x";
        Scrubber.Result mixinResult = scrubber.scrub(mixin + "\n", null);
        assertTrue(mixinResult.changed());
        assertEquals("[main/WARN]: Reference map 'x.refmap.json' could not be read from C:\\Users\\<user>\\x\n",
            mixinResult.text());
        assertEquals(1, mixinResult.redactedLines());

        Scrubber.Result self = scrubber.scrub("[main/INFO]: [LogScrubber] hidden?\n", null);
        assertTrue(self.changed());
        assertEquals("", self.text());
        assertEquals(1, self.removedLines());

        Scrubber.Result dropped = scrubber.scrub("[main/INFO]: Meteor at C:\\Users\\ExampleUser\\x\n", null);
        assertTrue(dropped.changed());
        assertEquals("", dropped.text());

        Scrubber.Result kept = scrubber.scrub("[main/INFO]: Reference map 'y' could not be read\n", null);
        assertFalse(kept.changed());
        assertEquals("[main/INFO]: Reference map 'y' could not be read\n", kept.text());
    }

    @Test
    void statsCountPerCategoryAndDroppedLines() {
        ScrubConfig config = base();
        config.literal = List.of("Meteor");
        config.redactUserPaths = true;
        config.redactIdentity = true;
        config.redactNetwork = true;
        config.hideHardware = true;
        Scrubber scrubber = compile(config);
        ScrubStats stats = new ScrubStats();
        String text = "[12:00:00] [main/INFO]: keep\n"
            + "[12:00:01] [main/INFO]: [Meteor] boom\n"
            + "[12:00:02] [main/INFO]: Setting user: Alex at C:\\Users\\ExampleUser\\x\n"
            + "[12:00:03] [main/INFO]: Connecting to 203.0.113.9:25565\n"
            + "[12:00:04] [main/INFO]: OpenGL Renderer: AMD Radeon\n";

        Scrubber.Result result = scrubber.scrub(text, stats);

        assertTrue(result.changed());
        assertEquals(1, result.removedLines());
        assertEquals(3, result.redactedLines());
        assertEquals(1, stats.get(ScrubStats.Category.DROPPED));
        assertEquals(1, stats.get(ScrubStats.Category.PATHS));
        assertEquals(1, stats.get(ScrubStats.Category.IDENTITY));
        assertEquals(1, stats.get(ScrubStats.Category.NETWORK));
        assertEquals(1, stats.get(ScrubStats.Category.HARDWARE));
        assertFalse(result.text().contains("Alex"));
        assertFalse(result.text().contains("Meteor"));
        assertFalse(result.text().contains("203.0.113.9"));
        assertFalse(result.text().contains("AMD Radeon"));
        assertTrue(result.text().contains("keep"));
    }

    @Test
    void recordGroupingDropsStackTraceMatchingEventAndRedactsKeptStackTrace() {
        ScrubConfig config = base();
        config.literal = List.of("Meteor");
        config.redactUserPaths = true;
        Scrubber scrubber = compile(config);
        String input = "[12:00:00] [main/INFO]: Failed\n"
            + "java.lang.RuntimeException: boom\n"
            + "\tat meteordevelopment.meteorclient.Foo.bar(Foo.java:1)\n"
            + "[12:00:01] [main/WARN]: other\n"
            + "java.lang.IllegalStateException: C:\\Users\\ExampleUser\\secret\n";

        Scrubber.Result result = scrubber.scrub(input, null);

        assertFalse(result.text().contains("meteorclient"));
        assertFalse(result.text().contains("Alex"));
        assertTrue(result.text().contains("[12:00:01] [main/WARN]: other"));
        assertTrue(result.text().contains("C:\\Users\\<user>\\secret"));
        assertEquals(3, result.removedLines());
    }

    @Test
    void previewListsDroppedAndRedactedLinesOnly() {
        ScrubConfig config = base();
        config.literal = List.of("Meteor");
        config.redactUserPaths = true;
        Scrubber scrubber = compile(config);
        String input = "[12:00:00] [main/INFO]: keep\n"
            + "[12:00:01] [main/INFO]: [Meteor] boom\n"
            + "[12:00:02] [main/INFO]: path C:\\Users\\ExampleUser\\x\n";

        List<Scrubber.PreviewLine> lines = scrubber.preview(input, 10);

        assertEquals(2, lines.size());
        assertTrue(lines.get(0).dropped());
        assertTrue(lines.get(0).original().contains("Meteor"));
        assertFalse(lines.get(1).dropped());
        assertTrue(lines.get(1).original().contains("ExampleUser"));
        assertTrue(lines.get(1).scrubbed().contains("<user>"));
    }

    @Test
    void hiddenModsDropSelectedModLinesEvenWhenWhitelisted() {
        ScrubConfig config = base();
        config.hiddenMods = List.of("opsec", "fabric-api");
        config.whitelist = List.of("Reference map .* could not be read");
        config.literal = List.of("Meteor");
        config.redactUserPaths = true;
        Scrubber scrubber = compile(config);
        ScrubStats stats = new ScrubStats();

        assertTrue(scrubber.matchesHiddenMod("[OpSec] Loaded config"));
        assertTrue(scrubber.matchesHiddenMod("\t- fabric-api 0.141.4"));
        assertFalse(scrubber.matchesHiddenMod("\t- sodium 0.8.14"));

        String text = "[12:00:00] [main/INFO]: keep\n"
            + "[12:00:01] [Render thread/INFO]: [OpSec] Loaded config - spoofAsVanilla: false\n"
            + "[12:00:02] [main/INFO]: Reference map 'x.refmap.json' could not be read from opsec\n"
            + "[12:00:03] [main/WARN]: Fabric API loaded\n"
            + "[12:00:04] [main/INFO]: path C:\\Users\\ExampleUser\\x\n";
        Scrubber.Result result = scrubber.scrub(text, stats);

        assertTrue(result.changed());
        assertEquals(3, result.removedLines());
        assertFalse(result.text().contains("OpSec"));
        assertFalse(result.text().contains("Fabric API"));
        assertFalse(result.text().contains("opsec"));
        assertTrue(result.text().contains("keep"));
        assertTrue(result.text().contains("C:\\Users\\<user>\\x"));
        assertEquals(3, stats.get(ScrubStats.Category.DROPPED));
        assertEquals(1, stats.get(ScrubStats.Category.PATHS));

        List<Scrubber.PreviewLine> preview = scrubber.preview(text, 10);
        assertEquals(4, preview.size());
        assertTrue(preview.stream().anyMatch(line -> line.dropped() && line.original().contains("OpSec")));
    }

    @Test
    void preambleLinesAreIndependentAndCrlfSurvives() {
        ScrubConfig config = base();
        config.literal = List.of("meteor-client");
        Scrubber scrubber = compile(config);
        String input = "\t- meteor-client 1.21.11-82\r\n"
            + "\t|-- safe-dep 1.0\r\n"
            + "\t- other 1.0\r\n";

        Scrubber.Result result = scrubber.scrub(input, null);

        assertEquals("\t|-- safe-dep 1.0\r\n\t- other 1.0\r\n", result.text());
        assertEquals(1, result.removedLines());

        Scrubber.Result untouched = scrubber.scrub("[main/INFO]: Hello\n", null);
        assertFalse(untouched.changed());
        assertEquals("[main/INFO]: Hello\n", untouched.text());
    }

    @Test
    void fabricModListIsFilteredLineByLineAndCountUpdated() {
        ScrubConfig config = base();
        config.hiddenMods = List.of("baritone", "meteor-client");
        Scrubber scrubber = compile(config);
        String input = "[15:36:14] [main/INFO]: Loading 8 mods:\n"
            + "\t- architectury 19.0.1\n"
            + "\t- baritone 1.15.0-2-g5393288c\n"
            + "\t   \\-- dev_babbaj_nether-pathfinder 1.4.1\n"
            + "\t- bobby 5.2.11.1+mc1.21.11\n"
            + "\t   |-- com_typesafe_config 1.4.2\n"
            + "\t- meteor-client 1.21.11-82\n"
            + "\t   \\-- org_reflections_reflections 0.10.2\n"
            + "\t- modmenu 17.0.1\n"
            + "[15:36:15] [main/INFO]: next line\n";

        Scrubber.Result result = scrubber.scrub(input, null);

        assertEquals("[15:36:14] [main/INFO]: Loading 4 mods:\n"
            + "\t- architectury 19.0.1\n"
            + "\t- bobby 5.2.11.1+mc1.21.11\n"
            + "\t   |-- com_typesafe_config 1.4.2\n"
            + "\t- modmenu 17.0.1\n"
            + "[15:36:15] [main/INFO]: next line\n", result.text());
        assertEquals(4, result.removedLines());
        assertTrue(result.changed());
    }

    @Test
    void resourceManagerLineKeepsOtherModsAndHideSelfRemovesOwnToken() {
        ScrubConfig config = base();
        config.hiddenMods = List.of("opsec", "meteor-client");
        config.hideSelf = false;
        String input = "[15:36:36] [Render thread/INFO]: Reloading ResourceManager: "
            + "vanilla, bobby, logscrubber, meteor-client, opsec, ui-utils, voicechat\n";

        Scrubber.Result keepSelf = compile(config).scrub(input, null);
        assertEquals("[15:36:36] [Render thread/INFO]: Reloading ResourceManager: "
            + "vanilla, bobby, logscrubber, ui-utils, voicechat\n", keepSelf.text());

        config.hideSelf = true;
        Scrubber.Result hideSelf = compile(config).scrub(input, null);
        assertEquals("[15:36:36] [Render thread/INFO]: Reloading ResourceManager: "
            + "vanilla, bobby, ui-utils, voicechat\n", hideSelf.text());
    }

    @Test
    void liveBodyRewritesModListAndResourceManagerWithoutRedaction() {
        ScrubConfig config = base();
        config.hiddenMods = List.of("meteor-client");
        Scrubber scrubber = compile(config);
        String modList = "Loading 2 mods:\n\t- meteor-client 1.2\n\t- modmenu 17.0.1";
        String resource = "Reloading ResourceManager: vanilla, meteor-client, voicechat";

        assertTrue(scrubber.mayRewriteEventMessage(modList));
        assertTrue(scrubber.matchesDropRecord("plain meteor-client line"));
        assertFalse(scrubber.matchesDropRecord(modList));
        Scrubber.Result listResult = scrubber.redactBody(modList, null);
        assertEquals("Loading 1 mods:\n\t- modmenu 17.0.1", listResult.text());
        Scrubber.Result resourceResult = scrubber.redactBody(resource, null);
        assertEquals("Reloading ResourceManager: vanilla, voicechat", resourceResult.text());
    }

    @Test
    void defaultsDropMinescriptOrphanAndDonutAhDebugLines() {
        Scrubber scrubber = compile(ScrubConfig.defaults());
        assertTrue(scrubber.matchesHiddenMod("\t- donutah 1.0.64"));
        assertTrue(scrubber.matchesHiddenMod("Error loading class: net/minescript/common/Minescript"));
        String input = "[15:53:56] [main/WARN]: Error loading class: net/minescript/common/Minescript (java.lang.ClassNotFoundException: net/minescript/common/Minescript)\n"
            + "[15:54:09] [Render thread/INFO]: [DonutAH] Initialized. API: http://203.0.113.9:3001/api\n"
            + "[15:54:09] [Render thread/INFO]: true\n"
            + "[15:54:09] [Render thread/INFO]: All\n"
            + "[15:54:09] [Render thread/INFO]: Blacklist\n"
            + "[15:54:09] [Render thread/INFO]: []\n"
            + "[15:54:09] [Render thread/INFO]: -156\n"
            + "[15:54:09] [Render thread/INFO]: 0.01\n"
            + "[15:54:09] [Render thread/INFO]: [Indigo] Different rendering plugin detected\n";

        Scrubber.Result result = scrubber.scrub(input, null);

        assertEquals("[15:54:09] [Render thread/INFO]: [Indigo] Different rendering plugin detected\n", result.text());
    }

    @Test
    void defaultsDropGenericHiddenModMessagesOffline() {
        Scrubber scrubber = compile(ScrubConfig.defaults());
        String input = "[15:51:50] [Render thread/INFO]: Latest version: 2.4.0 Current version: 2.4.0+1.21.11\n"
            + "[15:51:56] [Render thread/WARN]: Failed to load system font DejaVu Sans Regular (C:\\Windows\\Fonts\\DejaVuSans.ttf)\n"
            + "[15:51:57] [Render thread/INFO]: Found 108 font families.\n"
            + "[15:51:58] [Render thread/INFO]: Registering custom factories...\n"
            + "[15:51:58] [Render thread/INFO]: Registering modules...\n"
            + "[15:51:58] [Render thread/INFO]: Registering commands...\n"
            + "[15:51:58] [Render thread/INFO]: Registering HUD text presets...\n"
            + "[15:51:58] [Render thread/INFO]: Loading\n"
            + "[15:51:58] [Render thread/INFO]: Loaded in 132 milliseconds\n"
            + "[15:52:05] [Thread-15/INFO]: [STDOUT]: saving seeds...\n"
            + "[15:52:05] [Thread-16/INFO]: Saving\n"
            + "[15:52:05] [Render thread/INFO]: Loaded in 132 milliseconds for 5 chunks\n"
            + "[15:52:05] [Render thread/INFO]: keep this\n";

        Scrubber.Result result = scrubber.scrub(input, null);

        assertEquals("[15:52:05] [Render thread/INFO]: Loaded in 132 milliseconds for 5 chunks\n"
            + "[15:52:05] [Render thread/INFO]: keep this\n", result.text());
    }
}
