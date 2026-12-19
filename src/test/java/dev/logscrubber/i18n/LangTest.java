package dev.logscrubber.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

class LangTest {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\d+\\}");

    @AfterEach
    void reset() {
        Lang.setLanguage(Lang.DEFAULT);
    }

    private static Map<String, String> read(String code) throws Exception {
        try (InputStream in = LangTest.class.getResourceAsStream("/assets/logscrubber/lang/" + code + ".json")) {
            assertNotNull(in, "missing lang file " + code);
            Map<String, String> map = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8),
                new TypeToken<Map<String, String>>() { }.getType());
            assertNotNull(map);
            return map;
        }
    }

    private static Set<String> placeholders(String value) {
        Set<String> found = new TreeSet<>();
        Matcher matcher = PLACEHOLDER.matcher(value);
        while (matcher.find()) {
            found.add(matcher.group());
        }
        return found;
    }

    @Test
    void allLanguageFilesHaveTheSameKeysAndPlaceholders() throws Exception {
        Map<String, String> base = read(Lang.DEFAULT);
        assertFalse(base.isEmpty());
        Set<String> baseKeys = new TreeSet<>(base.keySet());
        for (String code : Lang.languages()) {
            Map<String, String> bundle = read(code);
            assertEquals(baseKeys, new TreeSet<>(bundle.keySet()), "keys differ in " + code);
            for (String key : baseKeys) {
                String value = bundle.get(key);
                assertFalse(value == null || value.isBlank(), "blank translation " + code + ":" + key);
                assertEquals(placeholders(base.get(key)), placeholders(value),
                    "placeholders differ in " + code + ":" + key);
            }
        }
    }

    @Test
    void switchingLanguageTranslatesAndFallsBackToEnglish() {
        Lang.setLanguage("es_es");
        assertEquals("es_es", Lang.language());
        assertEquals("ES", Lang.shortCode());
        assertTrue(Lang.t("button.done").equals("Listo"));

        Lang.setLanguage("pt_br");
        assertEquals("pt_br", Lang.language());
        assertTrue(Lang.t("mods.title").equals("Mods ocultos"));

        Lang.setLanguage("unknown");
        assertEquals("en_us", Lang.language());
        assertEquals("Done", Lang.t("button.done"));
        assertEquals("missing.key.here", Lang.t("missing.key.here"));
        assertEquals("Hidden: 2", Lang.t("mods.hiddenCount", 2));

        Lang.setLanguage("en_us");
        assertEquals("es_es", Lang.next());
        assertEquals("pt_br", Lang.next());
        assertEquals("en_us", Lang.next());
    }
}
