package dev.logscrubber.log4j;

import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.rewrite.RewritePolicy;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.impl.Log4jLogEvent;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.apache.logging.log4j.message.SimpleMessage;

import dev.logscrubber.clean.ScrubStats;
import dev.logscrubber.clean.Scrubber;

public final class ScrubbingRewritePolicy implements RewritePolicy {
    private final Scrubber scrubber;
    private final ScrubStats stats;
    private final PatternLayout bodyLayout;

    public ScrubbingRewritePolicy(Scrubber scrubber, ScrubStats stats, Configuration configuration) {
        this.scrubber = scrubber;
        this.stats = stats;
        this.bodyLayout = PatternLayout.newBuilder()
            .withPattern("%msg{nolookups}")
            .withConfiguration(configuration)
            .withAlwaysWriteExceptions(true)
            .build();
    }

    @Override
    public LogEvent rewrite(LogEvent event) {
        if (event == null || scrubber == null) {
            return event;
        }
        if (!scrubber.hasRedaction()) {
            String raw = event.getMessage() == null ? "" : event.getMessage().getFormattedMessage();
            if (!scrubber.mayRewriteEventMessage(raw)) {
                return event;
            }
        }
        try {
            CharSequence formatted = bodyLayout.toSerializable(event);
            String body = formatted == null ? "" : formatted.toString();
            Scrubber.Result bodyResult = scrubber.redactBody(body, stats);
            String newBody = bodyResult.text();

            String threadName = event.getThreadName();
            String newThreadName = threadName;
            boolean threadChanged = false;
            if (threadName != null && !threadName.isEmpty()) {
                Scrubber.Result threadResult = scrubber.redactBody(threadName, null);
                if (threadResult.changed()) {
                    newThreadName = threadResult.text();
                    threadChanged = true;
                }
            }

            if (!bodyResult.changed() && !threadChanged) {
                return event;
            }
            if (event.getThrown() != null) {
                newBody = stripTrailingLineBreak(newBody);
            }
            Log4jLogEvent.Builder builder = new Log4jLogEvent.Builder(event)
                .setMessage(new SimpleMessage(newBody))
                .setThrown(null)
                .setThrownProxy(null);
            if (threadChanged) {
                builder.setThreadName(newThreadName);
            }
            return builder.build();
        } catch (Throwable ignored) {
            // A logging rewrite must never break the logging call itself.
            return event;
        }
    }

    private static String stripTrailingLineBreak(String text) {
        if (text == null) {
            return "";
        }
        if (text.endsWith("\r\n")) {
            return text.substring(0, text.length() - 2);
        }
        if (text.endsWith("\n") || text.endsWith("\r")) {
            return text.substring(0, text.length() - 1);
        }
        return text;
    }
}
