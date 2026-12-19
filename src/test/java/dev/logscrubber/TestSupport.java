package dev.logscrubber;

import java.util.List;

import dev.logscrubber.clean.Scrubber;
import dev.logscrubber.config.ScrubConfig;

public final class TestSupport {
    private TestSupport() {
    }

    public static Scrubber scrubber(String... patterns) {
        ScrubConfig config = new ScrubConfig();
        config.hideSelf = false;
        config.literal = List.of(patterns);
        config.regex = List.of();
        config.whitelist = List.of();
        return Scrubber.compile(config, null);
    }
}
