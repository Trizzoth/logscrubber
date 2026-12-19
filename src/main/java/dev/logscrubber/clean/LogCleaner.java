package dev.logscrubber.clean;

import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.logscrubber.util.AtomicFile;

public final class LogCleaner {
    private static final Logger LOGGER = LoggerFactory.getLogger("LogScrubber");
    private static final AtomicBoolean CLEANED = new AtomicBoolean(false);

    private LogCleaner() {
    }

    public record Summary(int filesChanged, int filesScanned, int removedLines, int errors) {
    }

    public record ExportResult(Path file, int removedLines, int redactedLines) {
    }

    private record Counters(boolean changed, int removedLines, int redactedLines) {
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
        Path output = logs.resolve("latest-clean.log");
        Path temp = Files.createTempFile(logs, "." + output.getFileName() + ".", ".tmp");
        try {
            Counters counters;
            try (LineReader reader = new LineReader(new InputStreamReader(Files.newInputStream(latest), StandardCharsets.UTF_8));
                 Writer writer = new BufferedWriter(new OutputStreamWriter(Files.newOutputStream(temp), StandardCharsets.UTF_8))) {
                counters = process(reader, writer, scrubber, null);
            }
            AtomicFile.replace(temp, output);
            temp = null;
            return new ExportResult(output, counters.removedLines(), counters.redactedLines());
        } finally {
            if (temp != null) {
                Files.deleteIfExists(temp);
            }
        }
    }

    private static void scrubPlainFile(Path file, Scrubber scrubber, ScrubStats stats, Accumulator accumulator) {
        accumulator.scanned++;
        Path temp = null;
        try {
            if (Files.size(file) == 0) {
                return;
            }
            temp = Files.createTempFile(file.toAbsolutePath().getParent(), "." + file.getFileName() + ".", ".tmp");
            Counters counters;
            try (LineReader reader = new LineReader(new InputStreamReader(Files.newInputStream(file), StandardCharsets.UTF_8));
                 Writer writer = new BufferedWriter(new OutputStreamWriter(Files.newOutputStream(temp), StandardCharsets.UTF_8))) {
                counters = process(reader, writer, scrubber, stats);
            }
            if (!counters.changed()) {
                return;
            }
            AtomicFile.replace(temp, file);
            temp = null;
            accumulator.changed++;
            accumulator.removedLines += counters.removedLines();
        } catch (IOException | RuntimeException e) {
            accumulator.errors++;
            LOGGER.warn("LogScrubber: could not scrub {}: {}", file.getFileName(), e.toString());
        } finally {
            deleteTemp(temp);
        }
    }

    private static void scrubGzipFile(Path file, Scrubber scrubber, ScrubStats stats, Accumulator accumulator) {
        accumulator.scanned++;
        Path temp = null;
        try {
            if (Files.size(file) == 0) {
                return;
            }
            temp = Files.createTempFile(file.toAbsolutePath().getParent(), "." + file.getFileName() + ".", ".tmp");
            Counters counters;
            try (GZIPInputStream in = new GZIPInputStream(Files.newInputStream(file));
                 LineReader reader = new LineReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                 GZIPOutputStream out = new GZIPOutputStream(Files.newOutputStream(temp));
                 Writer writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8))) {
                counters = process(reader, writer, scrubber, stats);
            }
            if (!counters.changed()) {
                return;
            }
            AtomicFile.replace(temp, file);
            temp = null;
            accumulator.changed++;
            accumulator.removedLines += counters.removedLines();
        } catch (IOException | RuntimeException e) {
            accumulator.errors++;
            LOGGER.warn("LogScrubber: skipping unreadable gzip log {}: {}", file.getFileName(), e.toString());
        } finally {
            deleteTemp(temp);
        }
    }

    private static Counters process(LineReader lines, Writer writer, Scrubber scrubber, ScrubStats stats) throws IOException {
        StringBuilder record = new StringBuilder();
        boolean inRecord = false;
        boolean changed = false;
        int removedLines = 0;
        int redactedLines = 0;
        String raw;
        while ((raw = lines.nextLine()) != null) {
            String content = Scrubber.stripEnding(raw);
            if (Scrubber.isHeader(content)) {
                if (record.length() > 0) {
                    Scrubber.Result result = scrubber.scrub(record.toString(), stats);
                    writer.write(result.text());
                    changed |= result.changed();
                    removedLines += result.removedLines();
                    redactedLines += result.redactedLines();
                    record.setLength(0);
                }
                record.append(raw);
                inRecord = true;
            } else if (inRecord) {
                record.append(raw);
            } else {
                Scrubber.Result result = scrubber.scrub(raw, stats);
                writer.write(result.text());
                changed |= result.changed();
                removedLines += result.removedLines();
                redactedLines += result.redactedLines();
            }
        }
        if (record.length() > 0) {
            Scrubber.Result result = scrubber.scrub(record.toString(), stats);
            writer.write(result.text());
            changed |= result.changed();
            removedLines += result.removedLines();
            redactedLines += result.redactedLines();
        }
        return new Counters(changed, removedLines, redactedLines);
    }

    private static void deleteTemp(Path temp) {
        if (temp == null) {
            return;
        }
        try {
            Files.deleteIfExists(temp);
        } catch (IOException ignored) {
            // Best effort cleanup of the temporary file.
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

    private static final class LineReader implements Closeable {
        private final Reader in;
        private final char[] buffer = new char[8192];
        private int pos;
        private int len;

        LineReader(Reader in) {
            this.in = in;
        }

        private int read() throws IOException {
            if (pos >= len) {
                len = in.read(buffer);
                pos = 0;
                if (len <= 0) {
                    return -1;
                }
            }
            return buffer[pos++];
        }

        String nextLine() throws IOException {
            StringBuilder line = new StringBuilder();
            while (true) {
                int c = read();
                if (c == -1) {
                    return line.length() == 0 ? null : line.toString();
                }
                line.append((char) c);
                if (c == '\n') {
                    return line.toString();
                }
                if (c == '\r') {
                    int next = read();
                    if (next == '\n') {
                        line.append('\n');
                    } else if (next != -1) {
                        pos--;
                    }
                    return line.toString();
                }
            }
        }

        @Override
        public void close() throws IOException {
            in.close();
        }
    }
}
