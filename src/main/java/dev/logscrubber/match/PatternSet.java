package dev.logscrubber.match;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import dev.logscrubber.config.ScrubConfig;

public final class PatternSet {
    private final List<List<Pattern>> sources;

    private PatternSet(List<List<Pattern>> sources) {
        this.sources = List.copyOf(sources);
    }

    public static PatternSet empty() {
        return new PatternSet(List.of());
    }

    public static PatternSet compile(ScrubConfig config, Consumer<String> warnings) {
        if (config == null || !config.enabled || config.sources == null) {
            return empty();
        }

        List<List<Pattern>> compiledSources = new ArrayList<>();
        for (int i = 0; i < config.sources.size(); i++) {
            ScrubConfig.Source source = config.sources.get(i);
            if (source == null || Boolean.FALSE.equals(source.enabled) || source.patterns == null || source.patterns.isEmpty()) {
                continue;
            }

            String name = source.name == null || source.name.isBlank() ? "source-" + (i + 1) : source.name;
            boolean useRegex = source.regex != null ? source.regex : config.regex;
            boolean ignoreCase = source.caseInsensitive != null ? source.caseInsensitive : config.caseInsensitive;
            int flags = ignoreCase ? Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE : 0;

            List<Pattern> compiled = new ArrayList<>();
            for (String raw : source.patterns) {
                if (raw == null || raw.isEmpty()) {
                    if (warnings != null) warnings.accept("source '" + name + "': empty pattern skipped");
                    continue;
                }
                try {
                    compiled.add(Pattern.compile(useRegex ? raw : Pattern.quote(raw), flags));
                } catch (PatternSyntaxException e) {
                    if (warnings != null) warnings.accept("source '" + name + "': invalid regex '" + raw + "' skipped");
                }
            }
            if (!compiled.isEmpty()) compiledSources.add(List.copyOf(compiled));
        }
        return new PatternSet(compiledSources);
    }

    public boolean isEmpty() {
        return sources.isEmpty();
    }

    public boolean matches(String line) {
        if (line == null || line.isEmpty()) return false;
        for (List<Pattern> patterns : sources) {
            for (Pattern pattern : patterns) {
                if (pattern.matcher(line).find()) return true;
            }
        }
        return false;
    }
}
