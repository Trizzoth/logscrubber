package dev.logscrubber.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

public final class ScrubConfig {
    public static final String PROFILE_CUSTOM = "custom";
    public static final String PROFILE_DAILY = "daily";
    public static final String PROFILE_SUPPORT = "support";

    public boolean enabled = true;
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
    public List<String> literal = new ArrayList<>(List.of(
        "meteor-client", "ClientCheats", "Meteor", "clientcheats",
        "meteorplus", "Meteor+", "meteor-rejects", "Meteor Rejects", "meteorist",
        "TrouserStreak", "streak-addon", "pwn.noobs.trouserstreak",
        "baritone",
        "wurst", "Wurst Client", "net.wurstclient",
        "liquidbounce", "LiquidBounce", "net.ccbluex.liquidbounce",
        "bleachhack", "BleachHack", "org.bleachhack",
        "thunderhack", "ThunderHack", "thunder.hack",
        "asteroid",
        "boxclient", "Box Client",
        "fireclient", "FireClient",
        "optixclient", "Optix Client", "[Optix]"));
    public List<String> regex = new ArrayList<>();

    public static ScrubConfig defaults() {
        return new ScrubConfig();
    }

    public boolean hasRedaction() {
        return redactUserPaths || redactIdentity || redactNetwork || hideHardware;
    }

    public void applyProfile(Consumer<String> warnings) {
        String name = profile == null ? PROFILE_CUSTOM : profile.trim().toLowerCase(Locale.ROOT);
        switch (name) {
            case PROFILE_CUSTOM -> profile = PROFILE_CUSTOM;
            case PROFILE_DAILY -> {
                profile = PROFILE_DAILY;
                redactUserPaths = true;
                redactIdentity = true;
                redactNetwork = false;
                hideHardware = false;
            }
            case PROFILE_SUPPORT -> {
                profile = PROFILE_SUPPORT;
                redactUserPaths = true;
                redactIdentity = true;
                redactNetwork = true;
                hideHardware = true;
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
