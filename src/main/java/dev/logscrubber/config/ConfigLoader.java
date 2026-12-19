package dev.logscrubber.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import dev.logscrubber.clean.Scrubber;
import dev.logscrubber.i18n.Lang;
import dev.logscrubber.util.AtomicFile;

public final class ConfigLoader {
    public static final String FILE_NAME = "logscrubber.json";
    private static final Path CONFIG_PATH = Path.of("config", FILE_NAME);
    private static final Set<String> KNOWN_FIELDS = Set.of(
        "configVersion", "enabled", "language", "caseInsensitive", "hideSelf", "liveFilter",
        "redactUserPaths", "redactIdentity", "redactNetwork", "hideHardware",
        "scrubCrashReports", "stats", "profile", "whitelist", "hiddenMods", "literal", "regex");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private ConfigLoader() {
    }

    public record LoadResult(ScrubConfig config, Scrubber scrubber, boolean active, List<String> warnings) {
        public static LoadResult inactive(ScrubConfig config, List<String> warnings) {
            return new LoadResult(config, Scrubber.empty(), false, List.copyOf(warnings));
        }
    }

    public static void save(Path configDir, ScrubConfig config) throws IOException {
        Files.createDirectories(configDir);
        Path target = configDir.resolve(FILE_NAME);
        JsonObject output = new JsonObject();
        if (Files.isRegularFile(target)) {
            try {
                JsonElement existing = JsonParser.parseString(Files.readString(target, StandardCharsets.UTF_8));
                if (existing != null && existing.isJsonObject()) {
                    output = existing.getAsJsonObject();
                }
            } catch (JsonParseException | IOException ignored) {
                // Keep only known fields if the existing file cannot be parsed.
            }
        }
        JsonObject known = GSON.toJsonTree(config).getAsJsonObject();
        for (Map.Entry<String, JsonElement> entry : known.entrySet()) {
            output.add(entry.getKey(), entry.getValue());
        }
        byte[] bytes = (GSON.toJson(output) + System.lineSeparator()).getBytes(StandardCharsets.UTF_8);
        AtomicFile.write(target, bytes);
    }

    public static LoadResult load(Path configDir) {
        return load(configDir, null);
    }

    public static LoadResult load(Path configDir, Function<String, String> modNameResolver) {
        List<String> warnings = new ArrayList<>();
        Path file = configDir.resolve(FILE_NAME);
        ScrubConfig config;

        try {
            if (!Files.exists(file)) {
                config = ScrubConfig.defaults();
                save(configDir, config);
            } else {
                String json = Files.readString(file, StandardCharsets.UTF_8);
                JsonElement root = JsonParser.parseString(json);
                if (root == null || root.isJsonNull()) {
                    warnings.add(CONFIG_PATH + " is empty; doing nothing this session");
                    return LoadResult.inactive(null, warnings);
                }
                if (!root.isJsonObject()) {
                    warnings.add(CONFIG_PATH + " must be a JSON object; doing nothing this session");
                    return LoadResult.inactive(null, warnings);
                }
                JsonObject object = root.getAsJsonObject();
                for (String field : object.keySet()) {
                    if (!KNOWN_FIELDS.contains(field)) {
                        warnings.add("unknown config field '" + field + "' ignored");
                    }
                }
                config = GSON.fromJson(root, ScrubConfig.class);
                if (!object.has("configVersion") || config.configVersion < ScrubConfig.CURRENT_CONFIG_VERSION) {
                    mergeDefaultHiddenMods(config);
                    mergeDefaultLiterals(config);
                    mergeDefaultRegexes(config);
                    config.configVersion = ScrubConfig.CURRENT_CONFIG_VERSION;
                }
            }
        } catch (JsonParseException e) {
            warnings.add(CONFIG_PATH + " is not valid JSON; doing nothing this session");
            return LoadResult.inactive(null, warnings);
        } catch (IOException e) {
            warnings.add("could not read or create " + CONFIG_PATH + ": " + e.getMessage());
            return LoadResult.inactive(null, warnings);
        }

        if (config.language == null) {
            config.language = Lang.DEFAULT;
        } else {
            String requested = config.language.trim().toLowerCase(Locale.ROOT);
            if (!Lang.isSupported(requested)) {
                warnings.add("unknown language '" + config.language + "' ignored; using " + Lang.DEFAULT);
                config.language = Lang.DEFAULT;
            } else {
                config.language = requested;
            }
        }
        config.applyProfile(warnings::add);
        Scrubber scrubber = Scrubber.compile(config, warnings::add, modNameResolver);
        if (!config.enabled) {
            return new LoadResult(config, scrubber, false, List.copyOf(warnings));
        }
        if (scrubber.isEmpty()) {
            warnings.add("no valid patterns configured; doing nothing this session");
            return new LoadResult(config, scrubber, false, List.copyOf(warnings));
        }

        return new LoadResult(config, scrubber, true, List.copyOf(warnings));
    }

    private static void mergeDefaultHiddenMods(ScrubConfig config) {
        if (config.hiddenMods == null) {
            config.hiddenMods = new ArrayList<>();
        }
        mergeStrings(config.hiddenMods, ScrubConfig.DEFAULT_HIDDEN_MODS, true);
    }

    private static void mergeDefaultLiterals(ScrubConfig config) {
        if (config.literal == null) {
            config.literal = new ArrayList<>();
        }
        mergeStrings(config.literal, ScrubConfig.DEFAULT_LITERALS_V3, true);
        mergeStrings(config.literal, ScrubConfig.DEFAULT_LITERALS_V4, true);
    }

    private static void mergeDefaultRegexes(ScrubConfig config) {
        if (config.regex == null) {
            config.regex = new ArrayList<>();
        }
        mergeStrings(config.regex, ScrubConfig.DEFAULT_REGEXES, false);
    }

    private static void mergeStrings(List<String> target, List<String> defaults, boolean ignoreCase) {
        for (String value : defaults) {
            boolean present = target.stream()
                .anyMatch(existing -> existing != null && (ignoreCase
                    ? existing.trim().equalsIgnoreCase(value)
                    : existing.trim().equals(value)));
            if (!present) {
                target.add(value);
            }
        }
    }
}
