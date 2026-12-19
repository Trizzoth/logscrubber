package dev.logscrubber.clean;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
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

    public static void cleanupOnShutdown(Path gameDir, PatternSet patterns, Runnable beforeRewrite) {
        if (!CLEANED.compareAndSet(false, true)) {
            return;
        }
        if (gameDir == null || patterns == null || patterns.isEmpty()) {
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
            Summary summary = scrubLogsDirectory(gameDir.resolve("logs"), patterns);
            if (summary.filesChanged() > 0 || summary.errors() > 0) {
                LOGGER.info("LogScrubber cleaned {} file(s), removed {} line(s), {} error(s)",
                    summary.filesChanged(), summary.removedLines(), summary.errors());
            }
        } catch (Throwable t) {
            LOGGER.warn("LogScrubber cleanup failed: {}", t.toString());
        }
    }

    public static Summary scrubLogsDirectory(Path logsDir, PatternSet patterns) {
        if (logsDir == null || patterns == null || patterns.isEmpty() || !Files.isDirectory(logsDir)) {
            return new Summary(0, 0, 0, 0);
        }

        Accumulator accumulator = new Accumulator();

        Path latest = logsDir.resolve("latest.log");
        if (Files.isRegularFile(latest)) {
            scrubPlainFile(latest, patterns, accumulator);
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
                scrubGzipFile(path, patterns, accumulator);
            } else if (name.endsWith(".log")) {
                scrubPlainFile(path, patterns, accumulator);
            }
        }

        return accumulator.toSummary();
    }

    private static void scrubPlainFile(Path file, PatternSet patterns, Accumulator accumulator) {
        accumulator.scanned++;
        try {
            byte[] bytes = Files.readAllBytes(file);
            if (bytes.length == 0) {
                return;
            }
            String text = decodeUtf8(bytes);
            LogRecordScrubber.Result result = LogRecordScrubber.scrub(text, patterns);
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

    private static void scrubGzipFile(Path file, PatternSet patterns, Accumulator accumulator) {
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

            String text = decodeUtf8(raw);
            LogRecordScrubber.Result result = LogRecordScrubber.scrub(text, patterns);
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

    private static String decodeUtf8(byte[] bytes) throws IOException {
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE);
        return decoder.decode(ByteBuffer.wrap(bytes)).toString();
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
