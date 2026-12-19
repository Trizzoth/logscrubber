package dev.logscrubber.client;

import dev.logscrubber.LogScrubberMod;
import net.fabricmc.api.ClientModInitializer;

public final class LogScrubberClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        LogScrubberMod.ensureLiveFilter();
    }
}
