package dev.logscrubber;

import java.nio.file.Path;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.logscrubber.clean.LogCleaner;
import dev.logscrubber.config.ConfigLoader;
import dev.logscrubber.log4j.AppenderHook;
import dev.logscrubber.match.PatternSet;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

public final class LogScrubberMod implements PreLaunchEntrypoint {
    public static final String MOD_ID = "logscrubber";
    private static final Logger LOGGER = LoggerFactory.getLogger("LogScrubber");

    private static volatile PatternSet activePatterns;
    private static volatile Path gameDir;
    private static volatile boolean hideSelfActive;
    private static volatile boolean stoppingHookRan;

    @Override
    public void onPreLaunch() {
        if (FabricLoader.getInstance().getEnvironmentType() != EnvType.CLIENT) {
            return;
        }
        try {
            Path dir = FabricLoader.getInstance().getGameDir();
            gameDir = dir;

            ConfigLoader.LoadResult result = ConfigLoader.load(dir.resolve("config"));
            for (String warning : result.warnings()) {
                LOGGER.warn("Config warning: {}", warning);
            }
            if (!result.active()) {
                activePatterns = null;
                hideSelfActive = false;
                return;
            }

            activePatterns = result.patterns();
            hideSelfActive = result.config() != null && result.config().hideSelf;
            AppenderHook.install(result.patterns());
        } catch (Throwable t) {
            activePatterns = null;
            hideSelfActive = false;
            LOGGER.warn("Log filtering disabled after initialization failure: {}", t.toString());
        }
    }

    public static boolean hidesSelf() {
        return hideSelfActive;
    }

    public static void ensureLiveFilter() {
        if (activePatterns != null) {
            AppenderHook.ensureAttached();
        }
    }

    public static void onClientStopping() {
        if (stoppingHookRan) {
            return;
        }
        stoppingHookRan = true;
        PatternSet patterns = activePatterns;
        Path dir = gameDir;
        if (patterns == null || dir == null) {
            return;
        }
        LogCleaner.cleanupOnShutdown(dir, patterns, AppenderHook::detachAndClose);
    }
}
