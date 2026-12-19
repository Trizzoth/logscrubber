package dev.logscrubber.config;

import java.util.ArrayList;
import java.util.List;

public final class ScrubConfig {
    public boolean enabled = true;
    public boolean caseInsensitive = true;
    public boolean regex = false;
    public List<Source> sources = new ArrayList<>();

    public static ScrubConfig defaults() {
        ScrubConfig config = new ScrubConfig();
        config.sources.add(Source.of("meteor",
            List.of("meteor-client", "ClientCheats", "Meteor", "clientcheats")));
        config.sources.add(Source.of("meteor-addons",
            List.of("meteorplus", "Meteor+", "meteor-rejects", "Meteor Rejects", "meteorist")));
        config.sources.add(Source.of("trouserstreak",
            List.of("TrouserStreak", "streak-addon", "pwn.noobs.trouserstreak")));
        config.sources.add(Source.of("baritone", List.of("baritone")));
        config.sources.add(Source.of("wurst", List.of("wurst", "Wurst Client", "net.wurstclient")));
        config.sources.add(Source.of("liquidbounce",
            List.of("liquidbounce", "LiquidBounce", "net.ccbluex.liquidbounce")));
        config.sources.add(Source.of("bleachhack", List.of("bleachhack", "BleachHack", "org.bleachhack")));
        config.sources.add(Source.of("thunderhack", List.of("thunderhack", "ThunderHack", "thunder.hack")));
        return config;
    }

    public static final class Source {
        public String name;
        public Boolean enabled = Boolean.TRUE;
        public Boolean caseInsensitive;
        public Boolean regex;
        public List<String> patterns = new ArrayList<>();

        public static Source of(String name, List<String> patterns) {
            Source source = new Source();
            source.name = name;
            source.patterns = new ArrayList<>(patterns);
            return source;
        }
    }
}
