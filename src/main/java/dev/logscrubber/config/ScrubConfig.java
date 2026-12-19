package dev.logscrubber.config;

import java.util.ArrayList;
import java.util.List;

public final class ScrubConfig {
    public boolean enabled = true;
    public boolean caseInsensitive = true;
    public boolean hideSelf = true;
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
}
