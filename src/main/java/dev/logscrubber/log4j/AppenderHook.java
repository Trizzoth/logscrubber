package dev.logscrubber.log4j;

import java.io.RandomAccessFile;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Appender;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.appender.AbstractOutputStreamAppender;
import org.apache.logging.log4j.core.appender.ConsoleAppender;
import org.apache.logging.log4j.core.appender.rewrite.RewriteAppender;
import org.apache.logging.log4j.core.config.AppenderRef;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.logscrubber.clean.ScrubStats;
import dev.logscrubber.clean.Scrubber;

public final class AppenderHook {
    private static final Logger LOGGER = LoggerFactory.getLogger("LogScrubber");
    private static final Object LOCK = new Object();
    private static final String REWRITE_NAME = "LogScrubberRewrite";

    private static Scrubber scrubber;
    private static ScrubStats stats;
    private static boolean liveEnabled;
    private static Configuration attachedConfig;
    private static Appender attachedFileAppender;
    private static Appender attachedConsoleAppender;
    private static RewriteAppender attachedRewriteAppender;
    private static LoggerConfig attachedRoot;
    private static boolean listenerInstalled;
    private static boolean closed;
    private static boolean attaching;

    private AppenderHook() {
    }

    public static void install(Scrubber newScrubber, boolean enableLive, ScrubStats newStats) {
        synchronized (LOCK) {
            scrubber = newScrubber;
            stats = newStats;
            liveEnabled = enableLive;
            closed = false;
            attachedConfig = null;
            attachedFileAppender = null;
            attachedConsoleAppender = null;
            attachedRewriteAppender = null;
            attachedRoot = null;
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
        if (enableLive) {
            ensureAttached();
        }
    }

    public static void ensureAttached() {
        synchronized (LOCK) {
            if (closed || attaching || !liveEnabled || scrubber == null || scrubber.isEmpty()) {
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
                if (config == attachedConfig && isAttachedAlive()) {
                    return;
                }
                attach(config);
            } catch (Throwable t) {
                LOGGER.warn("LogScrubber: could not attach live filter: {}", t.toString());
            } finally {
                attaching = false;
            }
        }
    }

    static void attachForTest(Configuration config, Scrubber testScrubber, ScrubStats testStats) {
        synchronized (LOCK) {
            scrubber = testScrubber;
            stats = testStats;
            liveEnabled = true;
            closed = false;
            attaching = false;
            attachedConfig = null;
            attachedFileAppender = null;
            attachedConsoleAppender = null;
            attachedRewriteAppender = null;
            attachedRoot = null;
            attach(config);
        }
    }

    private static void attach(Configuration config) {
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
        Appender consoleAppender = findConsoleAppender(config);
        FileAppenderFilter filter = new FileAppenderFilter(scrubber, stats, config);
        attachRewrite(config, fileAppender, consoleAppender, filter);
        if (attachedFileAppender == fileAppender) {
            scrubExistingLog(fileAppender);
        }
    }


    private static void scrubExistingLog(Appender fileAppender) {
        scrubExistingLog(fileAppender, scrubber, stats);
    }

    static void scrubExistingLog(Appender fileAppender, Scrubber targetScrubber, ScrubStats targetStats) {
        if (!(fileAppender instanceof AbstractOutputStreamAppender<?> streamAppender) || targetScrubber == null) {
            return;
        }
        Object manager = streamAppender.getManager();
        if (manager == null) {
            return;
        }
        try {
            synchronized (manager) {
                RandomAccessFile raf = findRandomAccessFile(manager);
                if (raf == null) {
                    return;
                }
                flushManager(manager);
                long length = raf.length();
                // shortcut: rewrites latest.log in place through the appender's own file handle;
                // skip huge files instead of blocking startup.
                if (length <= 0 || length > 32L * 1024 * 1024) {
                    raf.seek(length);
                    return;
                }
                raf.seek(0);
                byte[] bytes = new byte[(int) length];
                raf.readFully(bytes);
                String text = new String(bytes, StandardCharsets.UTF_8);
                Scrubber.Result result = targetScrubber.scrub(text, targetStats);
                if (!result.changed()) {
                    raf.seek(length);
                    return;
                }
                byte[] out = result.text().getBytes(StandardCharsets.UTF_8);
                raf.seek(0);
                raf.write(out);
                raf.setLength(out.length);
                raf.seek(out.length);
                updateManagerSize(manager, out.length);
                flushManager(manager);
            }
        } catch (Throwable t) {
            LOGGER.warn("LogScrubber: could not clean existing latest.log: {}", t.toString());
        }
    }

    private static RandomAccessFile findRandomAccessFile(Object manager) throws ReflectiveOperationException {
        for (Class<?> type = manager.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField("randomAccessFile");
                if (field.getType() == RandomAccessFile.class) {
                    field.setAccessible(true);
                    Object value = field.get(manager);
                    if (value instanceof RandomAccessFile raf) {
                        return raf;
                    }
                }
            } catch (NoSuchFieldException ignored) {
                // continue up the manager hierarchy
            }
        }
        return null;
    }

    private static void updateManagerSize(Object manager, long size) {
        for (Class<?> type = manager.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField("size");
                if (field.getType() == long.class) {
                    field.setAccessible(true);
                    field.setLong(manager, size);
                    return;
                }
            } catch (NoSuchFieldException ignored) {
                // continue up the manager hierarchy
            } catch (IllegalAccessException ignored) {
                return;
            }
        }
    }

    private static void flushManager(Object manager) {
        try {
            Method flush = manager.getClass().getMethod("flush");
            flush.invoke(manager);
        } catch (ReflectiveOperationException ignored) {
            // flush is best effort
        }
    }

    private static boolean isAttachedAlive() {
        if (attachedFileAppender == null || !attachedFileAppender.isStarted()) {
            return false;
        }
        if (attachedConsoleAppender != null && !attachedConsoleAppender.isStarted()) {
            return false;
        }
        return attachedRewriteAppender == null || attachedRewriteAppender.isStarted();
    }

    private static void attachRewrite(Configuration config, Appender fileAppender, Appender consoleAppender,
                                      FileAppenderFilter filter) {
        String fileTarget = fileAppender.getName();
        LoggerConfig root = config.getRootLogger();
        if (fileTarget == null || root == null) {
            LOGGER.warn("LogScrubber: root logger or file appender name missing; live redaction not attached");
            return;
        }
        List<String> targets = new ArrayList<>();
        targets.add(fileTarget);
        if (consoleAppender != null && consoleAppender.getName() != null
            && !targets.contains(consoleAppender.getName())) {
            targets.add(consoleAppender.getName());
        }
        AppenderRef[] refs = new AppenderRef[targets.size()];
        for (int i = 0; i < targets.size(); i++) {
            refs[i] = AppenderRef.createAppenderRef(targets.get(i), null, null);
        }
        ScrubbingRewritePolicy policy = new ScrubbingRewritePolicy(scrubber, stats, config);
        RewriteAppender rewrite = RewriteAppender.createAppender(REWRITE_NAME, null, refs, config, policy, null);
        if (rewrite == null) {
            LOGGER.warn("LogScrubber: could not create rewrite appender; live redaction not attached");
            return;
        }
        config.addAppender(rewrite);
        rewrite.start();
        if (!rewrite.isStarted()) {
            LOGGER.warn("LogScrubber: rewrite appender failed to start; live redaction not attached");
            return;
        }
        for (String target : targets) {
            root.removeAppender(target);
        }
        root.addAppender(rewrite, null, filter);
        attachedConfig = config;
        attachedFileAppender = fileAppender;
        attachedConsoleAppender = consoleAppender;
        attachedRewriteAppender = rewrite;
        attachedRoot = root;
    }

    public static void detachAndClose() {
        Appender fileAppender;
        RewriteAppender rewriteAppender;
        LoggerConfig root;
        synchronized (LOCK) {
            closed = true;
            liveEnabled = false;
            scrubber = null;
            stats = null;
            fileAppender = attachedFileAppender;
            rewriteAppender = attachedRewriteAppender;
            root = attachedRoot;
            attachedConfig = null;
            attachedFileAppender = null;
            attachedConsoleAppender = null;
            attachedRewriteAppender = null;
            attachedRoot = null;
        }
        if (rewriteAppender != null) {
            try {
                if (root != null) {
                    root.removeAppender(rewriteAppender.getName());
                }
                rewriteAppender.stop();
            } catch (Throwable t) {
                LOGGER.warn("LogScrubber: error detaching rewrite appender: {}", t.toString());
            }
        }
        if (fileAppender == null) {
            try {
                LoggerContext context = (LoggerContext) LogManager.getContext(false);
                Configuration config = context == null ? null : context.getConfiguration();
                if (config != null) {
                    fileAppender = findFileAppender(config);
                }
            } catch (Throwable t) {
                LOGGER.warn("LogScrubber: could not locate file appender to close: {}", t.toString());
            }
        }
        if (fileAppender != null) {
            try {
                fileAppender.stop();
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

    private static Appender findConsoleAppender(Configuration config) {
        Appender fallback = null;
        for (Appender appender : config.getAppenders().values()) {
            if (!(appender instanceof ConsoleAppender)) {
                continue;
            }
            if ("SysOut".equals(appender.getName()) || "Console".equals(appender.getName())) {
                return appender;
            }
            if (fallback == null) {
                fallback = appender;
            }
        }
        return fallback;
    }
}
