package dev.logscrubber.clean;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.logscrubber.match.PatternSet;

public final class LogCleaner {
    private static final Logger LOGGER = LoggerFactory.getLogger("LogScrubber");
    private static final AtomicBoolean CLEANED = new AtomicBoolean(false);

    private LogCleaner() {
    }

    public record Summary(int filesChanged, int filesScanned, int removedLines, int errors) {
    }

    public record ExportResult(Path file, boolean changed, int removedLines, int redactedLines) {
    }

    public static void cleanupOnShutdown(Path gameDir, PatternSet patterns, Runnable beforeRewrite) {
        cleanupOnShutdown(gameDir, Scrubber.dropOnly(patterns), null, false, beforeRewrite);
    }

    public static void cleanupOnShutdown(Path gameDir, Scrubber scrubber, ScrubStats stats,
                                         boolean scrubCrashReports, Runnable beforeRewrite) {
        if (!CLEANED.compareAndSet(false, true)) {
            return;
        }
        if (gameDir == null || scrubber == null || scrubber.isEmpty()) {
            return;
        }
        try {
            if (beforeRewrite != null) {
                try {
                    beforeRewrite.run();
                } catch (Throwable t) {
                    LOGGER.warn("LogScrubber: could not close file appender cleanly: {}", t.toString());
                }
            }
            Summary summary = scrubLogsDirectory(gameDir.resolve("logs"), scrubber, stats);
            Summary crashes = scrubCrashReports ? scrubCrashReportsDirectory(gameDir, scrubber, stats)
                : new Summary(0, 0, 0, 0);
            if (summary.filesChanged() > 0 || summary.errors() > 0 || crashes.filesChanged() > 0 || crashes.errors() > 0) {
                LOGGER.info("LogScrubber cleaned {} log file(s), removed {} line(s), {} crash file(s), {} error(s)",
                    summary.filesChanged(), summary.removedLines(), crashes.filesChanged(),
                    summary.errors() + crashes.errors());
            }
        } catch (Throwable t) {
            LOGGER.warn("LogScrubber cleanup failed: {}", t.toString());
        }
    }

    public static Summary scrubLogsDirectory(Path logsDir, PatternSet patterns) {
        return scrubLogsDirectory(logsDir, Scrubber.dropOnly(patterns), null);
    }

    public static Summary scrubLogsDirectory(Path logsDir, Scrubber scrubber, ScrubStats stats) {
        if (logsDir == null || scrubber == null || scrubber.isEmpty() || !Files.isDirectory(logsDir)) {
            return new Summary(0, 0, 0, 0);
        }

        Accumulator accumulator = new Accumulator();

        Path latest = logsDir.resolve("latest.log");
        if (Files.isRegularFile(latest)) {
            scrubPlainFile(latest, scrubber, stats, accumulator);
        }

        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(logsDir)) {
            for (Path path : stream) {
                if (path == null || !Files.isRegularFile(path) || isExcluded(path)) {
                    continue;
                }
                files.add(path);
            }
        } catch (IOException e) {
            accumulator.errors++;
            LOGGER.warn("LogScrubber: could not list logs directory: {}", e.toString());
            return accumulator.toSummary();
        }

        files.sort(Comparator.comparing(path -> path.getFileName().toString()));

        for (Path path : files) {
            String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
            if (name.equals("latest.log")) {
                continue;
            }
            if (name.endsWith(".log.gz")) {
                scrubGzipFile(path, scrubber, stats, accumulator);
            } else if (name.endsWith(".log")) {
                scrubPlainFile(path, scrubber, stats, accumulator);
            }
        }

        return accumulator.toSummary();
    }

    public static Summary scrubCrashReportsDirectory(Path gameDir, Scrubber scrubber, ScrubStats stats) {
        if (gameDir == null || scrubber == null || scrubber.isEmpty()) {
            return new Summary(0, 0, 0, 0);
        }
        Path dir = gameDir.resolve("crash-reports");
        if (!Files.isDirectory(dir)) {
            return new Summary(0, 0, 0, 0);
        }
        Accumulator accumulator = new Accumulator();
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.txt")) {
            for (Path path : stream) {
                if (path != null && Files.isRegularFile(path)) {
                    files.add(path);
                }
            }
        } catch (IOException e) {
            accumulator.errors++;
            LOGGER.warn("LogScrubber: could not list crash-reports directory: {}", e.toString());
            return accumulator.toSummary();
        }
        files.sort(Comparator.comparing(path -> path.getFileName().toString()));
        for (Path path : files) {
            scrubPlainFile(path, scrubber, stats, accumulator);
        }
        return accumulator.toSummary();
    }

    public static boolean scrubFile(Path file, Scrubber scrubber, ScrubStats stats) {
        if (file == null || scrubber == null || scrubber.isEmpty() || !Files.isRegularFile(file)) {
            return false;
        }
        Accumulator accumulator = new Accumulator();
        scrubPlainFile(file, scrubber, stats, accumulator);
        return accumulator.changed > 0;
    }

    public static ExportResult exportCleanLog(Path gameDir, Scrubber scrubber) throws IOException {
        if (gameDir == null || scrubber == null) {
            throw new IOException("invalid export request");
        }
        Path logs = gameDir.resolve("logs");
        Path latest = logs.resolve("latest.log");
        if (!Files.isRegularFile(latest)) {
            throw new IOException("logs/latest.log not found");
        }
        String text = new String(Files.readAllBytes(latest), StandardCharsets.UTF_8);
        Scrubber.Result result = scrubber.scrub(text, null);
        Path output = logs.resolve("latest-clean.log");
        writeAtomically(output, result.text().getBytes(StandardCharsets.UTF_8));
        return new ExportResult(output, result.changed(), result.removedLines(), result.redactedLines());
    }

    private static void scrubPlainFile(Path file, Scrubber scrubber, ScrubStats stats, Accumulator accumulator) {
        accumulator.scanned++;
        try {
            byte[] bytes = Files.readAllBytes(file);
            if (bytes.length == 0) {
                return;
            }
            String text = new String(bytes, StandardCharsets.UTF_8);
            Scrubber.Result result = scrubber.scrub(text, stats);
            if (!result.changed()) {
                return;
            }
            writeAtomically(file, result.text().getBytes(StandardCharsets.UTF_8));
            accumulator.changed++;
            accumulator.removedLines += result.removedLines();
        } catch (IOException | RuntimeException e) {
            accumulator.errors++;
            LOGGER.warn("LogScrubber: could not scrub {}: {}", file.getFileName(), e.toString());
        }
    }

    private static void scrubGzipFile(Path file, Scrubber scrubber, ScrubStats stats, Accumulator accumulator) {
        accumulator.scanned++;
        try {
            byte[] compressed = Files.readAllBytes(file);
            if (compressed.length == 0) {
                return;
            }

            byte[] raw;
            try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
                raw = in.readAllBytes();
            }
            if (raw.length == 0) {
                return;
            }

            String text = new String(raw, StandardCharsets.UTF_8);
            Scrubber.Result result = scrubber.scrub(text, stats);
            if (!result.changed()) {
                return;
            }

            ByteArrayOutputStream buffer = new ByteArrayOutputStream(Math.max(64, raw.length / 2));
            try (GZIPOutputStream gz = new GZIPOutputStream(buffer)) {
                gz.write(result.text().getBytes(StandardCharsets.UTF_8));
            }
            writeAtomically(file, buffer.toByteArray());
            accumulator.changed++;
            accumulator.removedLines += result.removedLines();
        } catch (IOException | RuntimeException e) {
            accumulator.errors++;
            LOGGER.warn("LogScrubber: skipping unreadable gzip log {}: {}", file.getFileName(), e.toString());
        }
    }

    private static void writeAtomically(Path target, byte[] data) throws IOException {
        Path absolute = target.toAbsolutePath();
        Path directory = absolute.getParent();
        Path temp = Files.createTempFile(directory, "." + target.getFileName() + ".", ".tmp");
        try {
            Files.write(temp, data);
            try {
                Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    static boolean isExcluded(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.equals("debug.log") || name.equals("debug.log.gz")) {
            return true;
        }
        return name.startsWith("hs_err_pid") && (name.endsWith(".log") || name.endsWith(".log.gz"));
    }

    private static final class Accumulator {
        int changed;
        int scanned;
        int removedLines;
        int errors;

        Summary toSummary() {
            return new Summary(changed, scanned, removedLines, errors);
        }
    }
}
