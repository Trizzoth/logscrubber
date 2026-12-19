package dev.logscrubber;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.logscrubber.clean.LogCleaner;
import dev.logscrubber.clean.ScrubStats;
import dev.logscrubber.clean.Scrubber;
import dev.logscrubber.config.ConfigLoader;
import dev.logscrubber.config.ScrubConfig;
import dev.logscrubber.log4j.AppenderHook;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

public final class LogScrubberMod implements PreLaunchEntrypoint {
    public static final String MOD_ID = "logscrubber";
    private static final Logger LOGGER = LoggerFactory.getLogger("LogScrubber");
    private static final ScrubStats STATS = new ScrubStats();

    private static volatile Scrubber activeScrubber;
    private static volatile ScrubConfig activeConfig;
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
            STATS.reset();
            stoppingHookRan = false;

            Map<String, String> modNames = new HashMap<>();
            for (ModContainer container : FabricLoader.getInstance().getAllMods()) {
                modNames.put(container.getMetadata().getId(), container.getMetadata().getName());
            }
            ConfigLoader.LoadResult result = ConfigLoader.load(dir.resolve("config"), modNames::get);
            for (String warning : result.warnings()) {
                LOGGER.warn("Config warning: {}", warning);
            }
            if (!result.active()) {
                activeScrubber = null;
                activeConfig = null;
                hideSelfActive = false;
                return;
            }

            ScrubConfig config = result.config();
            activeConfig = config;
            activeScrubber = result.scrubber();
            hideSelfActive = config.hideSelf;
            AppenderHook.install(result.scrubber(), config.liveFilter, config.stats ? STATS : null);
            if (config.scrubCrashReports) {
                try {
                    LogCleaner.scrubCrashReportsDirectory(dir, result.scrubber(), config.stats ? STATS : null);
                } catch (Throwable t) {
                    LOGGER.warn("LogScrubber: could not scrub existing crash reports: {}", t.toString());
                }
            }
        } catch (Throwable t) {
            activeScrubber = null;
            activeConfig = null;
            hideSelfActive = false;
            LOGGER.warn("Log filtering disabled after initialization failure: {}", t.toString());
        }
    }

    public static boolean hidesSelf() {
        return hideSelfActive;
    }

    public static Scrubber activeScrubber() {
        return activeScrubber;
    }

    public static ScrubStats stats() {
        return STATS;
    }

    public static void ensureLiveFilter() {
        ScrubConfig config = activeConfig;
        if (activeScrubber != null && config != null && config.liveFilter) {
            AppenderHook.ensureAttached();
        }
    }

    public static void scrubCrashReport(Path file) {
        Scrubber scrubber = activeScrubber;
        ScrubConfig config = activeConfig;
        Path dir = gameDir;
        if (scrubber == null || config == null || !config.scrubCrashReports || file == null) {
            return;
        }
        try {
            Path target = Files.isRegularFile(file) ? file : (dir != null ? dir.resolve(file) : file);
            LogCleaner.scrubFile(target, scrubber, config.stats ? STATS : null);
        } catch (Throwable t) {
            LOGGER.warn("LogScrubber: could not scrub crash report: {}", t.toString());
        }
    }

    public static void onClientStopping() {
        if (stoppingHookRan) {
            return;
        }
        stoppingHookRan = true;
        Scrubber scrubber = activeScrubber;
        ScrubConfig config = activeConfig;
        Path dir = gameDir;
        if (scrubber == null || config == null || dir == null) {
            return;
        }
        LogCleaner.cleanupOnShutdown(dir, scrubber, config.stats ? STATS : null, config.scrubCrashReports,
            AppenderHook::detachAndClose);
    }
}
