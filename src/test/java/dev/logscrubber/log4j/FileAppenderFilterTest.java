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
}
