package dev.logscrubber.clean;

import dev.logscrubber.match.PatternSet;

public final class LogRecordScrubber {
    private LogRecordScrubber() {
    }

    public record Result(String text, boolean changed, int removedLines) {
    }

    public static Result scrub(String text, PatternSet patterns) {
        Scrubber.Result result = Scrubber.dropOnly(patterns).scrub(text, null);
        return new Result(result.text(), result.changed(), result.removedLines());
    }
}
