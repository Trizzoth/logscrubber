package dev.logscrubber.log4j;

import org.apache.logging.log4j.core.LifeCycle.State;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.filter.AbstractFilter;
import org.apache.logging.log4j.core.layout.PatternLayout;

import dev.logscrubber.clean.ScrubStats;
import dev.logscrubber.clean.Scrubber;
import dev.logscrubber.match.PatternSet;

public final class FileAppenderFilter extends AbstractFilter {
    public static final String PATTERN = "[%d{HH:mm:ss}] [%t/%level]: %msg{nolookups}%n";

    private final Scrubber scrubber;
    private final ScrubStats stats;
    private final PatternLayout layout;

    public FileAppenderFilter(PatternSet patterns, Configuration configuration) {
        this(Scrubber.dropOnly(patterns), null, configuration);
    }

    public FileAppenderFilter(Scrubber scrubber, ScrubStats stats, Configuration configuration) {
        super(Result.NEUTRAL, Result.NEUTRAL);
        this.scrubber = scrubber;
        this.stats = stats;
        this.layout = PatternLayout.newBuilder()
            .withPattern(PATTERN)
            .withConfiguration(configuration)
            .withAlwaysWriteExceptions(true)
            .build();
    }

    @Override
    public Result filter(LogEvent event) {
        if (event == null || scrubber == null || scrubber.isEmpty()) {
            return Result.NEUTRAL;
        }
        try {
            CharSequence formatted = layout.toSerializable(event);
            if (formatted == null || formatted.isEmpty()) {
                return Result.NEUTRAL;
            }
            String text = formatted.toString();
            if (scrubber.matchesHiddenMod(event.getLoggerName()) || scrubber.matchesDropRecord(text)) {
                if (stats != null) {
                    stats.add(ScrubStats.Category.DROPPED, scrubber.lineCount(text));
                }
                return Result.DENY;
            }
        } catch (Throwable ignored) {
            // A logging filter must never break the logging call itself.
        }
        return Result.NEUTRAL;
    }

    @Override
    public State getState() {
        return State.INITIALIZED;
    }
}
