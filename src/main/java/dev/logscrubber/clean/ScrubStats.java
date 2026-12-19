package dev.logscrubber.clean;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.LongAdder;

public final class ScrubStats {
    public enum Category {
        DROPPED("dropped"),
        PATHS("paths"),
        IDENTITY("identity"),
        NETWORK("network"),
        HARDWARE("hardware");

        private final String key;

        Category(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }
    }

    private final Map<Category, LongAdder> counters = new EnumMap<>(Category.class);

    public ScrubStats() {
        reset();
    }

    public void add(Category category, long lines) {
        if (category != null && lines > 0) {
            counters.get(category).add(lines);
        }
    }

    public long get(Category category) {
        return category == null ? 0 : counters.get(category).sum();
    }

    public void reset() {
        for (Category category : Category.values()) {
            counters.computeIfAbsent(category, key -> new LongAdder()).reset();
        }
    }
}
