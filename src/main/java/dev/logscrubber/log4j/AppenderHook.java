package dev.logscrubber.log4j;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Appender;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configuration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.logscrubber.match.PatternSet;

public final class AppenderHook {
    private static final Logger LOGGER = LoggerFactory.getLogger("LogScrubber");
    private static final Object LOCK = new Object();

    private static PatternSet patterns;
    private static Configuration attachedConfig;
    private static Appender attachedAppender;
    private static boolean listenerInstalled;
    private static boolean closed;
    private static boolean attaching;

    private AppenderHook() {
    }

    public static void install(PatternSet patternSet) {
        synchronized (LOCK) {
            patterns = patternSet;
            closed = false;
            attachedConfig = null;
            attachedAppender = null;
            if (!listenerInstalled) {
                try {
                    LoggerContext context = (LoggerContext) LogManager.getContext(false);
                    context.addPropertyChangeListener(event -> {
                        if (LoggerContext.PROPERTY_CONFIG.equals(event.getPropertyName())) {
                            ensureAttached();
                        }
                    });
                    listenerInstalled = true;
                } catch (Throwable t) {
                    LOGGER.warn("LogScrubber: could not register Log4j reconfiguration listener: {}", t.toString());
                }
            }
        }
        ensureAttached();
    }

    public static void ensureAttached() {
        synchronized (LOCK) {
            if (closed || attaching || patterns == null || patterns.isEmpty()) {
                return;
            }
            attaching = true;
            try {
                LoggerContext context = (LoggerContext) LogManager.getContext(false);
                if (context == null) {
                    return;
                }
                Configuration config = context.getConfiguration();
                if (config == null) {
                    return;
                }
                if (config == attachedConfig && attachedAppender != null && attachedAppender.isStarted()) {
                    return;
                }

                Appender fileAppender = findFileAppender(config);
                if (fileAppender == null) {
                    LOGGER.warn("LogScrubber: file appender for logs/latest.log not found; live filter not attached");
                    return;
                }
                if (!(fileAppender instanceof AbstractAppender abstractAppender)) {
                    LOGGER.warn("LogScrubber: unsupported file appender {}; live filter not attached",
                        fileAppender.getClass().getName());
                    return;
                }

                FileAppenderFilter filter = new FileAppenderFilter(patterns, config);
                abstractAppender.addFilter(filter);
                attachedConfig = config;
                attachedAppender = fileAppender;
            } catch (Throwable t) {
                LOGGER.warn("LogScrubber: could not attach live filter: {}", t.toString());
            } finally {
                attaching = false;
            }
        }
    }

    public static void detachAndClose() {
        Appender appender;
        synchronized (LOCK) {
            closed = true;
            appender = attachedAppender;
            attachedAppender = null;
            attachedConfig = null;
            patterns = null;
        }
        if (appender != null) {
            try {
                appender.stop();
            } catch (Throwable t) {
                LOGGER.warn("LogScrubber: error closing file appender: {}", t.toString());
            }
        }
    }

    private static Appender findFileAppender(Configuration config) {
        Appender fallback = null;
        for (Appender appender : config.getAppenders().values()) {
            if (appender == null) {
                continue;
            }
            String className = appender.getClass().getName();
            if (className.contains("Console") || className.contains("Listener")) {
                continue;
            }
            boolean fileLike = className.contains("RollingRandomAccessFile")
                || className.contains("RollingFile")
                || className.contains("RandomAccessFile")
                || className.contains("FileAppender");
            if (!fileLike) {
                continue;
            }
            if ("File".equals(appender.getName())) {
                return appender;
            }
            if (fallback == null) {
                fallback = appender;
            }
        }
        return fallback;
    }
}
