package dev.logscrubber.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import dev.logscrubber.match.PatternSet;

public final class ConfigLoader {
    public static final String FILE_NAME = "logscrubber.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private ConfigLoader() {
    }

    public record LoadResult(ScrubConfig config, PatternSet patterns, boolean active, List<String> warnings) {
        public static LoadResult inactive(ScrubConfig config, List<String> warnings) {
            return new LoadResult(config, PatternSet.empty(), false, List.copyOf(warnings));
        }
    }

    public static LoadResult load(Path configDir) {
        List<String> warnings = new ArrayList<>();
        Path file = configDir.resolve(FILE_NAME);
        ScrubConfig config;

        try {
            if (!Files.exists(file)) {
                Files.createDirectories(configDir);
                config = ScrubConfig.defaults();
                Files.writeString(file, GSON.toJson(config) + System.lineSeparator(), StandardCharsets.UTF_8);
            } else {
                String json = Files.readString(file, StandardCharsets.UTF_8);
                config = GSON.fromJson(json, ScrubConfig.class);
                if (config == null) {
                    warnings.add("config file is empty; doing nothing this session");
                    return LoadResult.inactive(null, warnings);
                }
            }
        } catch (JsonParseException e) {
            warnings.add("config file is not valid JSON; doing nothing this session");
            return LoadResult.inactive(null, warnings);
        } catch (IOException e) {
            warnings.add("could not read or create " + file.getFileName() + ": " + e.getMessage());
            return LoadResult.inactive(null, warnings);
        }

        if (!config.enabled) {
            return LoadResult.inactive(config, warnings);
        }

        PatternSet patterns = PatternSet.compile(config, warnings::add);
        if (patterns.isEmpty()) {
            warnings.add("no valid patterns configured; doing nothing this session");
            return LoadResult.inactive(config, warnings);
        }

        return new LoadResult(config, patterns, true, List.copyOf(warnings));
    }
}
