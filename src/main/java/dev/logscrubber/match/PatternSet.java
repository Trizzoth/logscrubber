package dev.logscrubber.match;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import dev.logscrubber.config.ScrubConfig;

public final class PatternSet {
    private static final Pattern SELF = Pattern.compile(
        Pattern.quote("logscrubber"), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private final List<Pattern> patterns;

    private PatternSet(List<Pattern> patterns) {
        this.patterns = List.copyOf(patterns);
    }

    public static PatternSet empty() {
        return new PatternSet(List.of());
    }

    public static PatternSet compile(ScrubConfig config, Consumer<String> warnings) {
        if (config == null) {
            return empty();
        }

        List<Pattern> compiled = new ArrayList<>();
        if (config.hideSelf) {
            compiled.add(SELF);
        }

        int flags = config.caseInsensitive ? Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE : 0;
        compileAll(config.literal, false, flags, "literal", compiled, warnings);
        compileAll(config.regex, true, flags, "regex", compiled, warnings);
        return new PatternSet(compiled);
    }

    public static PatternSet compileWhitelist(ScrubConfig config, Consumer<String> warnings) {
        if (config == null) {
            return empty();
        }
        List<Pattern> compiled = new ArrayList<>();
        int flags = config.caseInsensitive ? Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE : 0;
        compileAll(config.whitelist, true, flags, "whitelist", compiled, warnings);
        return new PatternSet(compiled);
    }

    private static void compileAll(List<String> entries, boolean asRegex, int flags, String label,
                                   List<Pattern> out, Consumer<String> warnings) {
        if (entries == null) {
            return;
        }
        for (String raw : entries) {
            if (raw == null || raw.isEmpty()) {
                if (warnings != null) warnings.accept(label + ": empty pattern skipped");
                continue;
            }
            try {
                out.add(Pattern.compile(asRegex ? raw : Pattern.quote(raw), flags));
            } catch (PatternSyntaxException e) {
                if (warnings != null) warnings.accept(label + ": invalid regex '" + raw + "' skipped");
            }
        }
    }

    public boolean isEmpty() {
        return patterns.isEmpty();
    }

    public boolean matches(String line) {
        if (line == null || line.isEmpty()) {
            return false;
        }
        for (Pattern pattern : patterns) {
            if (pattern.matcher(line).find()) {
                return true;
            }
        }
        return false;
    }
}
