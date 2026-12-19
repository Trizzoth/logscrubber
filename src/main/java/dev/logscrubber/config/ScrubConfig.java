package dev.logscrubber.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import dev.logscrubber.i18n.Lang;

public final class ScrubConfig {
    public static final String PROFILE_CUSTOM = "custom";
    public static final String PROFILE_DEFAULT = "default";
    public static final String PROFILE_DAILY = "daily";
    public static final String PROFILE_PRIVACY = "privacy";
    public static final String PROFILE_GHOST = "ghost";
    public static final int CURRENT_CONFIG_VERSION = 4;
    public static final List<String> DEFAULT_HIDDEN_MODS = List.of(
        "opsec", "exploitpreventer", "ui_utils",
        "meteor-client", "meteorplus", "meteor-rejects", "meteorist",
        "baritone", "streak-addon", "exploit-addon-public", "glazed",
        "minescript", "donutah",
        "wurst", "liquidbounce", "bleachhack", "thunderhack",
        "asteroid", "autism", "boxclient", "fireclient", "optixclient");
    public static final List<String> DEFAULT_LITERALS_V3 = List.of(
        "nether-pathfinder", "PantsMod", "Reflections took", "seedcrackerx-api");
    public static final List<String> DEFAULT_LITERALS_V4 = List.of(
        "Failed to load system font",
        "Registering custom factories...",
        "Registering modules...",
        "Registering commands...",
        "Registering HUD text presets...",
        "saving seeds...");
    public static final List<String> DEFAULT_REGEXES = List.of(
        "Latest version: \\S+ Current version: \\S+",
        "Found \\d+ font families\\.",
        "\\]: Loading$",
        "\\]: Loaded in \\d+ milliseconds$",
        "\\]: Saving$",
        "\\]: (?:All|Blacklist|true|false|-?\\d+(?:\\.\\d+)?|\\[\\])$");

    public int configVersion = CURRENT_CONFIG_VERSION;
    public boolean enabled = true;
    public String language = Lang.DEFAULT;
    public boolean caseInsensitive = true;
    public boolean hideSelf = false;
    public boolean liveFilter = true;
    public boolean redactUserPaths = false;
    public boolean redactIdentity = false;
    public boolean redactNetwork = false;
    public boolean hideHardware = false;
    public boolean scrubCrashReports = false;
    public boolean stats = true;
    public String profile = PROFILE_CUSTOM;
    public List<String> whitelist = new ArrayList<>(List.of(
        "Reference map .* could not be read"));
    public List<String> hiddenMods = new ArrayList<>(DEFAULT_HIDDEN_MODS);
    public List<String> literal = defaultLiterals();
    public List<String> regex = new ArrayList<>(DEFAULT_REGEXES);

    private static List<String> defaultLiterals() {
        List<String> values = new ArrayList<>(List.of(
            "Protecting against: TrackPack",
            "meteor-client", "ClientCheats", "Meteor", "clientcheats",
            "meteorplus", "Meteor+", "meteor-rejects", "Meteor Rejects", "meteorist",
            "TrouserStreak", "streak-addon", "pwn.noobs.trouserstreak",
            "baritone",
            "wurst", "Wurst Client", "net.wurstclient",
            "liquidbounce", "LiquidBounce", "net.ccbluex.liquidbounce",
            "bleachhack", "BleachHack", "org.bleachhack",
            "thunderhack", "ThunderHack", "thunder.hack",
            "asteroid", "autism",
            "boxclient", "Box Client",
            "fireclient", "FireClient",
            "optixclient", "Optix Client", "[Optix]"));
        values.addAll(DEFAULT_LITERALS_V3);
        values.addAll(DEFAULT_LITERALS_V4);
        return values;
    }

    public static ScrubConfig defaults() {
        return new ScrubConfig();
    }

    public boolean hasRedaction() {
        return redactUserPaths || redactIdentity || redactNetwork || hideHardware;
    }

    private void resetToggles() {
        hideSelf = false;
        liveFilter = true;
        redactUserPaths = false;
        redactIdentity = false;
        redactNetwork = false;
        hideHardware = false;
        scrubCrashReports = false;
        stats = true;
    }

    public void applyProfile(Consumer<String> warnings) {
        String name = profile == null ? PROFILE_CUSTOM : profile.trim().toLowerCase(Locale.ROOT);
        switch (name) {
            case PROFILE_CUSTOM -> profile = PROFILE_CUSTOM;
            case PROFILE_DEFAULT -> {
                profile = PROFILE_DEFAULT;
                resetToggles();
            }
            case PROFILE_DAILY -> {
                profile = PROFILE_DAILY;
                resetToggles();
                redactUserPaths = true;
                redactIdentity = true;
            }
            case PROFILE_PRIVACY, "support" -> {
                profile = PROFILE_PRIVACY;
                resetToggles();
                redactUserPaths = true;
                redactIdentity = true;
                redactNetwork = true;
                hideHardware = true;
                scrubCrashReports = true;
            }
            case PROFILE_GHOST -> {
                // Cheat/stealth profile: no visible redactions, just hide LogScrubber traces.
                profile = PROFILE_GHOST;
                resetToggles();
                hideSelf = true;
                scrubCrashReports = true;
            }
            default -> {
                if (warnings != null) {
                    warnings.accept("unknown profile '" + profile + "' ignored; using configured toggles");
                }
                profile = PROFILE_CUSTOM;
            }
        }
    }

    public void useProfile(String name) {
        profile = name;
        applyProfile(null);
    }
}
