package dev.logscrubber.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import dev.logscrubber.clean.Scrubber;
import dev.logscrubber.i18n.Lang;

public final class ConfigLoader {
    public static final String FILE_NAME = "logscrubber.json";
    private static final Path CONFIG_PATH = Path.of("config", FILE_NAME);
    private static final Set<String> KNOWN_FIELDS = Set.of(
        "enabled", "language", "caseInsensitive", "hideSelf", "liveFilter",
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
        Path temp = Files.createTempFile(configDir, "." + FILE_NAME + ".", ".tmp");
        try {
            Files.writeString(temp, GSON.toJson(config) + System.lineSeparator(), StandardCharsets.UTF_8);
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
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
                Files.createDirectories(configDir);
                config = ScrubConfig.defaults();
                Files.writeString(file, GSON.toJson(config) + System.lineSeparator(), StandardCharsets.UTF_8);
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
                for (String field : root.getAsJsonObject().keySet()) {
                    if (!KNOWN_FIELDS.contains(field)) {
                        warnings.add("unknown config field '" + field + "' ignored");
                    }
                }
                config = GSON.fromJson(root, ScrubConfig.class);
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
}
