package dev.logscrubber.match;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.logscrubber.config.ScrubConfig;

class PatternSetTest {
    private static PatternSet compile(boolean regex, boolean caseInsensitive, String... patterns) {
        ScrubConfig config = new ScrubConfig();
        config.regex = regex;
        config.caseInsensitive = caseInsensitive;
        config.sources = List.of(ScrubConfig.Source.of("test", List.of(patterns)));
        return PatternSet.compile(config, null);
    }

    @Test
    void literalIsSubstringAndQuotesRegexMeta() {
        PatternSet patterns = compile(false, false, "Meteor+", "a.b");

        assertTrue(patterns.matches("prefix Meteor+ suffix"));
        assertFalse(patterns.matches("Meteor"));
        assertFalse(patterns.matches("Meteorr"));
        assertTrue(patterns.matches("a.b"));
        assertFalse(patterns.matches("axb"));
    }

    @Test
    void caseInsensitiveUsesUnicode() {
        assertTrue(compile(false, true, "Meteor").matches("mEtEoR"));
        assertFalse(compile(false, false, "Meteor").matches("meteor"));
    }

    @Test
    void regexModeAndAnchorsPerLine() {
        PatternSet patterns = compile(true, false, "meteor(-client|-rejects)", "^exact$");

        assertTrue(patterns.matches("x meteor-client y"));
        assertTrue(patterns.matches("meteor-rejects"));
        assertTrue(patterns.matches("exact"));
        assertFalse(patterns.matches("meteor"));
        assertFalse(patterns.matches("meteor-plus"));
        assertFalse(patterns.matches("x exact"));
    }
}
