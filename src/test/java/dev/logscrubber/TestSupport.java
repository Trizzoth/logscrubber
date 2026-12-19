package dev.logscrubber;

import java.util.List;

import dev.logscrubber.config.ScrubConfig;
import dev.logscrubber.match.PatternSet;

public final class TestSupport {
    private TestSupport() {
    }

    public static PatternSet patterns(String... patterns) {
        ScrubConfig config = new ScrubConfig();
        config.sources = List.of(ScrubConfig.Source.of("test", List.of(patterns)));
        return PatternSet.compile(config, null);
    }
}
