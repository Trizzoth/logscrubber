package dev.logscrubber.log4j;

import org.apache.logging.log4j.core.LifeCycle.State;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.filter.AbstractFilter;
import org.apache.logging.log4j.core.layout.PatternLayout;

import dev.logscrubber.match.PatternSet;

public final class FileAppenderFilter extends AbstractFilter {
    public static final String PATTERN = "[%d{HH:mm:ss}] [%t/%level]: %msg{nolookups}%n";

    private final PatternSet patterns;
    private final PatternLayout layout;

    public FileAppenderFilter(PatternSet patterns, Configuration configuration) {
        super(Result.NEUTRAL, Result.NEUTRAL);
        this.patterns = patterns;
        this.layout = PatternLayout.newBuilder()
            .withPattern(PATTERN)
            .withConfiguration(configuration)
            .withAlwaysWriteExceptions(true)
            .build();
    }

    @Override
    public Result filter(LogEvent event) {
        if (event == null || patterns == null || patterns.isEmpty()) {
            return Result.NEUTRAL;
        }
        try {
            CharSequence formatted = layout.toSerializable(event);
            if (formatted == null || formatted.isEmpty()) {
                return Result.NEUTRAL;
            }
            for (String line : formatted.toString().split("\\R", -1)) {
                if (patterns.matches(line)) {
                    return Result.DENY;
                }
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
