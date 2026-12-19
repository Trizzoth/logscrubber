package dev.logscrubber.clean;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import dev.logscrubber.match.PatternSet;

public final class LogRecordScrubber {
    private static final Pattern HEADER = Pattern.compile("^\\[\\d{2}:\\d{2}:\\d{2}\\] \\[[^\\]]+/[A-Z]+\\]: ");

    private LogRecordScrubber() {
    }

    public record Result(String text, boolean changed, int removedLines, int removedRecords) {
    }

    public static Result scrub(String text, PatternSet patterns) {
        if (text == null || text.isEmpty() || patterns == null || patterns.isEmpty()) {
            return new Result(text == null ? "" : text, false, 0, 0);
        }

        List<String> lines = splitLinesWithEndings(text);
        if (lines.isEmpty()) {
            return new Result(text, false, 0, 0);
        }

        List<List<String>> records = new ArrayList<>();
        List<String> current = null;
        boolean seenHeader = false;

        for (String raw : lines) {
            String content = stripEnding(raw);
            if (HEADER.matcher(content).find()) {
                current = new ArrayList<>();
                current.add(raw);
                records.add(current);
                seenHeader = true;
            } else if (!seenHeader) {
                records.add(List.of(raw));
            } else {
                current.add(raw);
            }
        }

        StringBuilder out = new StringBuilder(text.length());
        boolean changed = false;
        int removedLines = 0;
        int removedRecords = 0;

        for (List<String> record : records) {
            boolean matched = false;
            for (String raw : record) {
                if (patterns.matches(stripEnding(raw))) {
                    matched = true;
                    break;
                }
            }
            if (matched) {
                changed = true;
                removedLines += record.size();
                if (!record.isEmpty() && HEADER.matcher(stripEnding(record.get(0))).find()) {
                    removedRecords++;
                }
                continue;
            }
            for (String raw : record) {
                out.append(raw);
            }
        }

        if (!changed) {
            return new Result(text, false, 0, 0);
        }
        return new Result(out.toString(), true, removedLines, removedRecords);
    }

    static List<String> splitLinesWithEndings(String text) {
        List<String> lines = new ArrayList<>();
        int start = 0;
        int length = text.length();
        for (int i = 0; i < length; i++) {
            char c = text.charAt(i);
            if (c == '\n' || c == '\r') {
                int end = i + 1;
                if (c == '\r' && end < length && text.charAt(end) == '\n') {
                    end++;
                }
                lines.add(text.substring(start, end));
                i = end - 1;
                start = end;
            }
        }
        if (start < length) {
            lines.add(text.substring(start));
        }
        return lines;
    }

    static String stripEnding(String raw) {
        int end = raw.length();
        while (end > 0) {
            char c = raw.charAt(end - 1);
            if (c == '\n' || c == '\r') {
                end--;
            } else {
                break;
            }
        }
        return raw.substring(0, end);
    }
}
