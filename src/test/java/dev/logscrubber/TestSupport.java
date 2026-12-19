package dev.logscrubber;

import java.util.List;

import dev.logscrubber.config.ScrubConfig;
import dev.logscrubber.match.PatternSet;

public final class TestSupport {
    private TestSupport() {
    }

    public static PatternSet patterns(String... patterns) {
        ScrubConfig config = new ScrubConfig();
        config.hideSelf = false;
        config.literal = List.of(patterns);
        config.regex = List.of();
        return PatternSet.compile(config, null);
    }
}
