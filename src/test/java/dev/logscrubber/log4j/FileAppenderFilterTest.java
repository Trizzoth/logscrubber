package dev.logscrubber.log4j;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.Filter;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.impl.Log4jLogEvent;
import org.apache.logging.log4j.message.SimpleMessage;
import org.junit.jupiter.api.Test;

import dev.logscrubber.TestSupport;

class FileAppenderFilterTest {
    private static LogEvent event(String message, Throwable thrown) {
        return Log4jLogEvent.newBuilder()
            .setLoggerName("test")
            .setLevel(Level.INFO)
            .setMessage(new SimpleMessage(message))
            .setTimeMillis(System.currentTimeMillis())
            .setThreadName("main")
            .setThrown(thrown)
            .build();
    }

    private static FileAppenderFilter filter(String... patterns) {
        LoggerContext context = new LoggerContext("test");
        return new FileAppenderFilter(TestSupport.scrubber(patterns), null, context.getConfiguration());
    }

    @Test
    void deniesMatchingFormattedEventAndPassesCleanOnes() {
        FileAppenderFilter filter = filter("Meteor", "Wurst");

        assertEquals(Filter.Result.DENY, filter.filter(event("[Meteor] hi", null)));
        assertEquals(Filter.Result.DENY, filter.filter(event("x Wurst y", null)));
        assertEquals(Filter.Result.NEUTRAL, filter.filter(event("hello", null)));
    }

    @Test
    void checksStackTraceEvenWhenMessageIsClean() {
        FileAppenderFilter filter = filter("Wurst");

        assertEquals(Filter.Result.DENY, filter.filter(event("Failed", new IllegalStateException("boom Wurst"))));
    }

    @Test
    void passesModListAndResourceManagerEventsToRewrite() {
        LoggerContext context = new LoggerContext("test");
        dev.logscrubber.config.ScrubConfig config = new dev.logscrubber.config.ScrubConfig();
        config.literal = java.util.List.of();
        config.regex = java.util.List.of();
        config.whitelist = java.util.List.of();
        config.hiddenMods = java.util.List.of("meteor-client");
        FileAppenderFilter filter = new FileAppenderFilter(
            dev.logscrubber.clean.Scrubber.compile(config, null), null, context.getConfiguration());

        assertEquals(Filter.Result.NEUTRAL, filter.filter(event(
            "Loading 2 mods:\n\t- meteor-client 1.2\n\t- modmenu 17.0.1", null)));
        assertEquals(Filter.Result.NEUTRAL, filter.filter(event(
            "Reloading ResourceManager: vanilla, meteor-client, voicechat", null)));
        assertEquals(Filter.Result.DENY, filter.filter(event("meteor-client standalone", null)));
    }
}
