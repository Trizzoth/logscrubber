package dev.logscrubber.i18n;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

public final class Lang {
    public static final String DEFAULT = "en_us";
    private static final List<String> LANGUAGES = List.of(DEFAULT, "es_es", "pt_br");
    private static final Gson GSON = new Gson();
    private static final Map<String, String> FALLBACK = load(DEFAULT);
    private static String current = DEFAULT;
    private static Map<String, String> bundle = FALLBACK;

    private Lang() {
    }

    public static List<String> languages() {
        return LANGUAGES;
    }

    public static boolean isSupported(String code) {
        return code != null && LANGUAGES.contains(code);
    }

    public static String normalize(String code) {
        return isSupported(code) ? code : DEFAULT;
    }

    public static void setLanguage(String code) {
        current = normalize(code);
        Map<String, String> loaded = load(current);
        bundle = loaded.isEmpty() ? FALLBACK : loaded;
    }

    public static String language() {
        return current;
    }

    public static String next() {
        int index = LANGUAGES.indexOf(current);
        setLanguage(LANGUAGES.get((index + 1) % LANGUAGES.size()));
        return current;
    }

    public static String shortCode() {
        return switch (current) {
            case "es_es" -> "ES";
            case "pt_br" -> "PT";
            default -> "EN";
        };
    }

    public static String nativeName() {
        return switch (current) {
            case "es_es" -> "Español";
            case "pt_br" -> "Português";
            default -> "English";
        };
    }

    public static String t(String key, Object... args) {
        String value = bundle.get(key);
        if (value == null) {
            value = FALLBACK.getOrDefault(key, key);
        }
        for (int i = 0; i < args.length; i++) {
            value = value.replace("{" + i + "}", String.valueOf(args[i]));
        }
        return value;
    }

    private static Map<String, String> load(String code) {
        try (InputStream in = Lang.class.getResourceAsStream("/assets/logscrubber/lang/" + code + ".json")) {
            if (in == null) {
                return Map.of();
            }
            Map<String, String> map = GSON.fromJson(new InputStreamReader(in, StandardCharsets.UTF_8),
                new TypeToken<Map<String, String>>() { }.getType());
            return map == null ? Map.of() : Map.copyOf(map);
        } catch (IOException | RuntimeException e) {
            return Map.of();
        }
    }
}
