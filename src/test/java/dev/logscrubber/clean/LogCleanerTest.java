package dev.logscrubber.clean;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.logscrubber.TestSupport;
import dev.logscrubber.config.ScrubConfig;

class LogCleanerTest {
    private static final Scrubber SCRUBBER = TestSupport.scrubber("Meteor", "Wurst");
    private static final String DIRTY = "[12:00:00] [main/INFO]: [Meteor] boom\n[12:00:01] [main/INFO]: keep\n";
    private static final String CLEAN = "[12:00:01] [main/INFO]: keep\n";

    @TempDir
    Path tmp;

    private static Scrubber redactionScrubber() {
        ScrubConfig config = new ScrubConfig();
        config.hideSelf = false;
        config.literal = List.of("Meteor");
        config.regex = List.of();
        config.whitelist = List.of();
        config.redactUserPaths = true;
        return Scrubber.compile(config, null);
    }

    @Test
    void missingLogsDirectoryIsNoOp() {
        assertEquals(new LogCleaner.Summary(0, 0, 0, 0), LogCleaner.scrubLogsDirectory(tmp.resolve("nope"), SCRUBBER, null));
    }

    @Test
    void scrubsLatestPlainAndGzipWhileLeavingExcludedAndUnchangedFilesAlone() throws Exception {
        Path logs = Files.createDirectories(tmp.resolve("logs"));
        Files.writeString(logs.resolve("latest.log"), DIRTY);
        Files.writeString(logs.resolve("extra.log"), DIRTY);
        Files.writeString(logs.resolve("clean.log"), CLEAN);
        Files.write(logs.resolve("empty.log"), new byte[0]);
        Files.write(logs.resolve("old.log.gz"), gzip(DIRTY));
        byte[] cleanGzip = gzip(CLEAN);
        Files.write(logs.resolve("clean.log.gz"), cleanGzip);
        byte[] corrupt = {1, 2, 3};
        Files.write(logs.resolve("corrupt.log.gz"), corrupt);
        Files.write(logs.resolve("empty.log.gz"), new byte[0]);
        Files.writeString(logs.resolve("hs_err_pid123.log"), DIRTY);
        Files.writeString(logs.resolve("debug.log"), DIRTY);
        byte[] debugGzip = gzip(DIRTY);
        Files.write(logs.resolve("debug.log.gz"), debugGzip);
        Files.createDirectory(logs.resolve("nested.log"));

        LogCleaner.Summary summary = LogCleaner.scrubLogsDirectory(logs, SCRUBBER, null);

        assertEquals(3, summary.filesChanged());
        assertEquals(8, summary.filesScanned());
        assertEquals(3, summary.removedLines());
        assertEquals(1, summary.errors());
        assertEquals(CLEAN, Files.readString(logs.resolve("latest.log")));
        assertEquals(CLEAN, Files.readString(logs.resolve("extra.log")));
        assertEquals(CLEAN, Files.readString(logs.resolve("clean.log")));
        assertEquals(0, Files.size(logs.resolve("empty.log")));
        assertEquals(CLEAN, gunzip(Files.readAllBytes(logs.resolve("old.log.gz"))));
        assertArrayEquals(cleanGzip, Files.readAllBytes(logs.resolve("clean.log.gz")));
        assertArrayEquals(corrupt, Files.readAllBytes(logs.resolve("corrupt.log.gz")));
        assertEquals(0, Files.size(logs.resolve("empty.log.gz")));
        assertEquals(DIRTY, Files.readString(logs.resolve("hs_err_pid123.log")));
        assertEquals(DIRTY, Files.readString(logs.resolve("debug.log")));
        assertArrayEquals(debugGzip, Files.readAllBytes(logs.resolve("debug.log.gz")));
        try (var names = Files.list(logs)) {
            assertFalse(names.anyMatch(p -> p.getFileName().toString().endsWith(".tmp")));
        }

        LogCleaner.Summary second = LogCleaner.scrubLogsDirectory(logs, SCRUBBER, null);
        assertEquals(0, second.filesChanged());
        assertEquals(0, second.removedLines());
        assertEquals(1, second.errors());
        assertTrue(Files.exists(logs.resolve("old.log.gz")));
    }

    @Test
    void streamingCleanMatchesScrubberOnMixedEndingsAndEvents() throws Exception {
        Path logs = Files.createDirectories(tmp.resolve("logs"));
        String input = "preamble keep\r\n"
            + "\t- Meteor preamble drop\n"
            + "[12:00:00] [main/INFO]: Failed\n"
            + "java.lang.RuntimeException: boom\r\n"
            + "\tat example.Foo.bar(Foo.java:1)\r"
            + "[12:00:01] [main/INFO]: keep\n";
        Files.writeString(logs.resolve("latest.log"), input);
        Scrubber scrubber = TestSupport.scrubber("Meteor");

        LogCleaner.scrubLogsDirectory(logs, scrubber, null);

        assertEquals(scrubber.scrub(input, null).text(), Files.readString(logs.resolve("latest.log")));
    }

    @Test
    void cleanupOnShutdownRunsHookOnceAndScrubsLogs() throws Exception {
        Path logs = Files.createDirectories(tmp.resolve("logs"));
        Files.writeString(logs.resolve("latest.log"), DIRTY);
        AtomicBoolean closed = new AtomicBoolean(false);

        LogCleaner.cleanupOnShutdown(tmp, SCRUBBER, null, false, () -> closed.set(true));

        assertTrue(closed.get());
        assertEquals(CLEAN, Files.readString(logs.resolve("latest.log")));

        Files.writeString(logs.resolve("latest.log"), DIRTY);
        LogCleaner.cleanupOnShutdown(tmp, SCRUBBER, null, false, () -> {
            throw new AssertionError("second run must not call the hook");
        });
        assertEquals(DIRTY, Files.readString(logs.resolve("latest.log")));
    }

    @Test
    void scrubsRedactionAndDropInLogsDirectory() throws Exception {
        Path logs = Files.createDirectories(tmp.resolve("logs"));
        String dirty = "[12:00:00] [main/INFO]: [Meteor] boom\n"
            + "[12:00:01] [main/INFO]: path C:\\Users\\ExampleUser\\AppData\\x\n";
        Files.writeString(logs.resolve("latest.log"), dirty);
        ScrubStats stats = new ScrubStats();

        LogCleaner.Summary summary = LogCleaner.scrubLogsDirectory(logs, redactionScrubber(), stats);

        assertEquals(1, summary.filesChanged());
        assertEquals(1, summary.removedLines());
        String clean = Files.readString(logs.resolve("latest.log"));
        assertFalse(clean.contains("Meteor"));
        assertFalse(clean.contains("Alex"));
        assertTrue(clean.contains("C:\\Users\\<user>\\AppData\\x"));
        assertEquals(1, stats.get(ScrubStats.Category.DROPPED));
        assertEquals(1, stats.get(ScrubStats.Category.PATHS));
    }

    @Test
    void exportCleanLogWritesScrubbedCopyAndLeavesOriginalUntouched() throws Exception {
        Path logs = Files.createDirectories(tmp.resolve("logs"));
        String dirty = "[12:00:00] [main/INFO]: [Meteor] boom\n"
            + "[12:00:01] [main/INFO]: path C:\\Users\\ExampleUser\\AppData\\x\n";
        Files.writeString(logs.resolve("latest.log"), dirty);

        LogCleaner.ExportResult result = LogCleaner.exportCleanLog(tmp, redactionScrubber());

        assertEquals(dirty, Files.readString(logs.resolve("latest.log")));
        assertEquals(1, result.removedLines());
        assertEquals(1, result.redactedLines());
        Path output = logs.resolve("latest-clean.log");
        assertEquals(output, result.file());
        assertEquals("[12:00:01] [main/INFO]: path C:\\Users\\<user>\\AppData\\x\n", Files.readString(output));
    }

    @Test
    void scrubsCrashReportsTxtOnlyWithSameRules() throws Exception {
        Path crashes = Files.createDirectories(tmp.resolve("crash-reports"));
        String report = "---- Minecraft Crash Report ----\n"
            + "\t- meteor-client 1.21.11-82\n"
            + "Caused by: C:\\Users\\ExampleUser\\secret\n";
        Files.writeString(crashes.resolve("crash-2026-12-19_12.00.00-client.txt"), report);
        Files.writeString(crashes.resolve("notes.log"), report);
        ScrubStats stats = new ScrubStats();

        LogCleaner.Summary summary = LogCleaner.scrubCrashReportsDirectory(tmp, redactionScrubber(), stats);

        assertEquals(1, summary.filesChanged());
        assertEquals(1, summary.removedLines());
        String clean = Files.readString(crashes.resolve("crash-2026-12-19_12.00.00-client.txt"));
        assertFalse(clean.contains("meteor-client"));
        assertFalse(clean.contains("Alex"));
        assertTrue(clean.contains("C:\\Users\\<user>\\secret"));
        assertEquals(report, Files.readString(crashes.resolve("notes.log")));
        assertEquals(1, stats.get(ScrubStats.Category.DROPPED));
        assertEquals(1, stats.get(ScrubStats.Category.PATHS));
    }

    private static byte[] gzip(String text) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(buffer)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
        return buffer.toByteArray();
    }

    private static String gunzip(byte[] data) throws Exception {
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(data))) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
