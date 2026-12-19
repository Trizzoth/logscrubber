package dev.logscrubber.log4j;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.ConsoleAppender;
import org.apache.logging.log4j.core.appender.RollingRandomAccessFileAppender;
import org.apache.logging.log4j.core.appender.rolling.SizeBasedTriggeringPolicy;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.apache.logging.log4j.core.impl.Log4jLogEvent;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.apache.logging.log4j.message.SimpleMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.logscrubber.clean.Scrubber;
import dev.logscrubber.config.ScrubConfig;

class AppenderHookTest {
    @TempDir
    Path tmp;

    private static LogEvent event(String message) {
        return Log4jLogEvent.newBuilder()
            .setLoggerName("test")
            .setLevel(Level.INFO)
            .setMessage(new SimpleMessage(message))
            .setTimeMillis(System.currentTimeMillis())
            .setThreadName("main")
            .build();
    }

    @Test
    void scrubsExistingFileThroughRealAppenderAndKeepsAppending() throws Exception {
        LoggerContext context = new LoggerContext("test");
        Configuration config = context.getConfiguration();
        Path log = tmp.resolve("latest.log");
        PatternLayout layout = PatternLayout.newBuilder()
            .withPattern(FileAppenderFilter.PATTERN)
            .withConfiguration(config)
            .withAlwaysWriteExceptions(true)
            .build();
        RollingRandomAccessFileAppender appender = RollingRandomAccessFileAppender.newBuilder()
            .withFileName(log.toString())
            .withFilePattern(tmp.resolve("%d{yyyy-MM-dd}-%i.log.gz").toString())
            .withAppend(true)
            .withName("File")
            .withLayout(layout)
            .withPolicy(SizeBasedTriggeringPolicy.createPolicy("10 MB"))
            .withConfiguration(config)
            .build();
        appender.start();
        ScrubConfig cfg = new ScrubConfig();
        cfg.hideSelf = false;
        cfg.literal = List.of("Meteor");
        cfg.regex = List.of();
        cfg.whitelist = List.of();
        cfg.redactUserPaths = true;
        Scrubber scrubber = Scrubber.compile(cfg, null);
        try {
            appender.append(event("[Meteor] boom"));
            appender.append(event("keep path C:\\Users\\ExampleUser\\x"));

            AppenderHook.scrubExistingLog(appender, scrubber, null);

            appender.append(event("after scrub"));
        } finally {
            appender.stop();
        }

        String text = Files.readString(log);
        assertFalse(text.contains("Meteor"));
        assertTrue(text.contains("keep path C:\\Users\\<user>\\x"));
        assertTrue(text.contains("after scrub"));
    }

    private static final ByteArrayOutputStream SHARED_CONSOLE = new ByteArrayOutputStream();
    private static final PrintStream SHARED_OUT = new PrintStream(SHARED_CONSOLE, true, StandardCharsets.UTF_8);

    private Configuration attachFileAndConsole(Path log, Scrubber scrubber) {
        LoggerContext context = new LoggerContext("test-console");
        Configuration config = context.getConfiguration();
        for (String name : List.copyOf(config.getAppenders().keySet())) {
            config.getRootLogger().removeAppender(name);
        }
        PatternLayout layout = PatternLayout.newBuilder()
            .withPattern(FileAppenderFilter.PATTERN)
            .withConfiguration(config)
            .withAlwaysWriteExceptions(true)
            .build();
        RollingRandomAccessFileAppender file = RollingRandomAccessFileAppender.newBuilder()
            .withFileName(log.toString())
            .withFilePattern(tmp.resolve("%d{yyyy-MM-dd}-%i.log.gz").toString())
            .withAppend(true)
            .withName("File")
            .withLayout(layout)
            .withPolicy(SizeBasedTriggeringPolicy.createPolicy("10 MB"))
            .withConfiguration(config)
            .build();
        ConsoleAppender console = ConsoleAppender.newBuilder()
            .setName("SysOut")
            .setTarget(ConsoleAppender.Target.SYSTEM_OUT)
            .setFollow(true)
            .setLayout(layout)
            .setConfiguration(config)
            .build();
        file.start();
        console.start();
        fileAppender = file;
        consoleAppender = console;
        config.addAppender(file);
        config.addAppender(console);
        LoggerConfig root = config.getRootLogger();
        root.setLevel(Level.INFO);
        root.addAppender(file, Level.INFO, null);
        root.addAppender(console, Level.INFO, null);
        AppenderHook.attachForTest(config, scrubber, null);
        return config;
    }

    private RollingRandomAccessFileAppender fileAppender;
    private ConsoleAppender consoleAppender;

    private static ScrubConfig config() {
        ScrubConfig cfg = new ScrubConfig();
        cfg.hideSelf = false;
        cfg.literal = List.of("Meteor");
        cfg.regex = List.of();
        cfg.whitelist = List.of();
        return cfg;
    }

    private void runConsoleAndFileScrub(boolean redaction) throws Exception {
        Path log = tmp.resolve("latest.log");
        SHARED_CONSOLE.reset();
        PrintStream originalOut = System.out;
        System.setOut(SHARED_OUT);
        ScrubConfig cfg = config();
        cfg.redactUserPaths = redaction;
        Configuration config = attachFileAndConsole(log, Scrubber.compile(cfg, null));
        try {
            config.getRootLogger().log(event("[Meteor] boom"));
            config.getRootLogger().log(event("keep path C:\\Users\\ExampleUser\\x"));
        } finally {
            System.setOut(originalOut);
            if (consoleAppender != null) {
                consoleAppender.stop();
            }
            if (fileAppender != null) {
                fileAppender.stop();
            }
        }
        String printed = SHARED_CONSOLE.toString(StandardCharsets.UTF_8);
        String text = Files.readString(log);
        assertFalse(printed.contains("Meteor"));
        assertFalse(text.contains("Meteor"));
        assertTrue(printed.contains(redaction ? "keep path C:\\Users\\<user>\\x" : "keep path C:\\Users\\ExampleUser\\x"),
            "printed=[" + printed + "] file=[" + text + "]");
        assertTrue(text.contains(redaction ? "keep path C:\\Users\\<user>\\x" : "keep path C:\\Users\\ExampleUser\\x"));
    }

    @Test
    void filtersConsoleAndFileWhenRedactionIsOff() throws Exception {
        runConsoleAndFileScrub(false);
    }

    @Test
    void scrubsModListAndResourceLineInConsoleAndFile() throws Exception {
        Path log = tmp.resolve("latest.log");
        SHARED_CONSOLE.reset();
        PrintStream originalOut = System.out;
        System.setOut(SHARED_OUT);
        ScrubConfig cfg = config();
        cfg.literal = List.of();
        cfg.hiddenMods = List.of("meteor-client");
        Configuration config = attachFileAndConsole(log, Scrubber.compile(cfg, null));
        try {
            config.getRootLogger().log(event(
                "Loading 3 mods:\n\t- meteor-client 1.2\n\t- modmenu 17.0.1\n\t- sodium 0.8"));
            config.getRootLogger().log(event(
                "Reloading ResourceManager: vanilla, meteor-client, voicechat"));
        } finally {
            System.setOut(originalOut);
            if (consoleAppender != null) {
                consoleAppender.stop();
            }
            if (fileAppender != null) {
                fileAppender.stop();
            }
        }
        for (String out : List.of(SHARED_CONSOLE.toString(StandardCharsets.UTF_8), Files.readString(log))) {
            assertTrue(out.contains("Loading 2 mods:"), out);
            assertFalse(out.contains("meteor-client"), out);
            assertTrue(out.contains("- modmenu 17.0.1"), out);
            assertTrue(out.contains("Reloading ResourceManager: vanilla, voicechat"), out);
        }
    }

    @Test
    void redactsConsoleAndFileWhenRedactionIsOn() throws Exception {
        runConsoleAndFileScrub(true);
    }
}
