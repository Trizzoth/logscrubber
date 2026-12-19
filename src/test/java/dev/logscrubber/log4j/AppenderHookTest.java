package dev.logscrubber.log4j;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.RollingRandomAccessFileAppender;
import org.apache.logging.log4j.core.appender.rolling.SizeBasedTriggeringPolicy;
import org.apache.logging.log4j.core.config.Configuration;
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
}
