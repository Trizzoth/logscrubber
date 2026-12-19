package dev.logscrubber.log4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.impl.Log4jLogEvent;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.apache.logging.log4j.message.SimpleMessage;
import org.junit.jupiter.api.Test;

import dev.logscrubber.clean.ScrubStats;
import dev.logscrubber.clean.Scrubber;
import dev.logscrubber.config.ScrubConfig;

class ScrubbingRewritePolicyTest {
    private static final String UUID = "22222222-2222-4222-8222-222222222222";

    private static Scrubber scrubber(boolean paths, boolean identity) {
        ScrubConfig config = new ScrubConfig();
        config.hideSelf = false;
        config.literal = List.of();
        config.regex = List.of();
        config.whitelist = List.of();
        config.redactUserPaths = paths;
        config.redactIdentity = identity;
        return Scrubber.compile(config, null);
    }

    private static LogEvent event(Level level, String thread, String message, Throwable thrown) {
        return Log4jLogEvent.newBuilder()
            .setLoggerName("test")
            .setLevel(level)
            .setThreadName(thread)
            .setMessage(new SimpleMessage(message))
            .setThrown(thrown)
            .setTimeMillis(System.currentTimeMillis())
            .build();
    }

    private static PatternLayout fileLayout(LoggerContext context) {
        return PatternLayout.newBuilder()
            .withPattern("[%d{HH:mm:ss}] [%t/%level]: %msg{nolookups}%n")
            .withConfiguration(context.getConfiguration())
            .withAlwaysWriteExceptions(true)
            .build();
    }

    @Test
    void redactsMessageAndThreadNameUuidAndFormatsLikeVanilla() {
        LoggerContext context = new LoggerContext("test");
        ScrubStats stats = new ScrubStats();
        ScrubbingRewritePolicy policy = new ScrubbingRewritePolicy(scrubber(false, true), stats, context.getConfiguration());
        LogEvent original = event(Level.INFO, "AudioChannelThread-" + UUID,
            "[voicechat] Closed audio channel " + UUID, null);

        LogEvent rewritten = policy.rewrite(original);

        assertNotSame(original, rewritten);
        assertNull(rewritten.getThrown());
        assertEquals("AudioChannelThread-<uuid>", rewritten.getThreadName());
        assertEquals("[voicechat] Closed audio channel <uuid>", rewritten.getMessage().getFormattedMessage());
        String out = fileLayout(context).toSerializable(rewritten).toString();
        assertTrue(out.contains("[AudioChannelThread-<uuid>/INFO]: [voicechat] Closed audio channel <uuid>"));
        assertFalse(out.contains(UUID));
        assertEquals(1, stats.get(ScrubStats.Category.IDENTITY));
    }

    @Test
    void preservesStackTraceInMessageWithoutExtraBlankLine() {
        LoggerContext context = new LoggerContext("test");
        String path = "C:\\Users\\ExampleUser\\AppData";
        ScrubbingRewritePolicy policy = new ScrubbingRewritePolicy(scrubber(true, false), null, context.getConfiguration());
        LogEvent original = event(Level.ERROR, "main", "Failed " + path,
            new IllegalStateException("boom " + path));

        LogEvent rewritten = policy.rewrite(original);

        assertNotSame(original, rewritten);
        assertNull(rewritten.getThrown());
        String body = rewritten.getMessage().getFormattedMessage();
        assertTrue(body.contains("Failed C:\\Users\\<user>\\AppData"));
        assertTrue(body.contains("IllegalStateException: boom C:\\Users\\<user>\\AppData"));
        assertFalse(body.contains("Alex"));
        String out = fileLayout(context).toSerializable(rewritten).toString();
        assertTrue(out.contains("[main/ERROR]: Failed C:\\Users\\<user>\\AppData"));
        assertTrue(out.contains("IllegalStateException: boom C:\\Users\\<user>\\AppData"));
        assertFalse(out.contains("Alex"));
        String lineSep = System.lineSeparator();
        assertTrue(out.endsWith(lineSep));
        assertFalse(out.endsWith(lineSep + lineSep));
        assertEquals(1, out.split("\\[main/ERROR\\]", -1).length - 1);
    }

    @Test
    void returnsSameEventWhenNothingChanges() {
        LoggerContext context = new LoggerContext("test");
        ScrubbingRewritePolicy policy = new ScrubbingRewritePolicy(scrubber(true, true), null, context.getConfiguration());
        LogEvent original = event(Level.INFO, "main", "hello world", null);

        assertSame(original, policy.rewrite(original));
    }

    @Test
    void whitelistedLineIsKeptButPrivatePathIsStillRedacted() {
        LoggerContext context = new LoggerContext("test");
        ScrubConfig config = new ScrubConfig();
        config.hideSelf = false;
        config.literal = List.of();
        config.regex = List.of();
        config.whitelist = List.of("Reference map .* could not be read");
        config.redactUserPaths = true;
        Scrubber scrubber = Scrubber.compile(config, null);
        ScrubbingRewritePolicy policy = new ScrubbingRewritePolicy(scrubber, null, context.getConfiguration());
        LogEvent original = event(Level.WARN, "main",
            "Reference map 'x.refmap.json' could not be read from C:\\Users\\ExampleUser\\x", null);

        LogEvent rewritten = policy.rewrite(original);

        assertNotSame(original, rewritten);
        String body = rewritten.getMessage().getFormattedMessage();
        assertTrue(body.contains("Reference map 'x.refmap.json' could not be read"));
        assertTrue(body.contains("C:\\Users\\<user>\\x"));
        assertFalse(body.contains("ExampleUser"));
    }
}
