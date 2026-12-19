package dev.logscrubber.clean;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.logscrubber.config.ScrubConfig;
import dev.logscrubber.match.PatternSet;

public final class Scrubber {
    // shortcut: assumes the vanilla Log4j line header; upgrade if Minecraft changes its log pattern.
    private static final Pattern HEADER = Pattern.compile("^\\[\\d{2}:\\d{2}:\\d{2}\\] \\[[^\\]]+/[A-Z]+\\]: ");
    private static final Pattern SELF = Pattern.compile(
        Pattern.quote("logscrubber"), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private static final Pattern USER_PATH = Pattern.compile(
        "(?i)((?:[A-Za-z]:)?[\\\\/]+Users[\\\\/]+)([^\\\\/:\\s\"'<>|?*]+)");
    private static final Pattern SHORT_USER = Pattern.compile(
        "(?i)(?<![A-Za-z0-9_])[A-Z][A-Z0-9_]{1,6}~[1-9](?![A-Za-z0-9_])");

    private static final Pattern UUID = Pattern.compile(
        "\\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\b");
    private static final Pattern SETTING_USER = Pattern.compile("(?i)(Setting user:\\s*)\\S+");
    private static final Pattern LOGGED_IN = Pattern.compile("(?i)(logged in(?: as)?\\s*[:=]?\\s*)[^\\s,;'\"]+");
    private static final Pattern SESSION_NAME = Pattern.compile(
        "(?i)(\\bsession(?:\\s+name)?\\s*[:=]\\s*['\"]?)[^\\s'\",;]+");
    private static final Pattern VOICECHAT_NAME = Pattern.compile(
        "(?i)(\\[voicechat\\][^\\n]*?\\b(?:name|player|username|user)\\b\\s*[:=]\\s*['\"]?)([^\\s'\",;]+)");

    private static final String TLD = "(?:com|net|org|io|dev|app|gg|cloud|me|tv|co|info|biz|xyz|site|online|store|club|example|test|invalid|localhost|edu|gov|mil|int|ai|sh|so|to|cc|ly|gl|us|uk|de|fr|es|ca|jp|cn|ru|br|au|nl|eu|ch|it|se|no|fi|pl|be|at|dk|cz|pt|gr|ro|hu|tr|mx|ar|cl|pe|kr|tw|hk|sg|in|id|ph|vn|th|my|nz|za)";
    private static final Pattern URL = Pattern.compile("(?i)\\bhttps?://[^\\s\"'<>]+?(?=[\\s\"'<>,;)\\]]|$)");
    private static final Pattern DOMAIN_PORT = Pattern.compile(
        "(?i)\\b(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\\.)+" + TLD + ":\\d{1,5}\\b");
    private static final Pattern DOMAIN = Pattern.compile(
        "(?i)\\b(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\\.)+" + TLD + "\\b");
    private static final Pattern STACK_OR_EXCEPTION = Pattern.compile(
        "^\\s*at\\s+|^\\s*Caused by:\\s|\\b(?:Exception|Error|Throwable)\\b");
    private static final Pattern NETWORK_WORD = Pattern.compile(
        "(?i)\\b(?:api|endpoint|webhook|https?|url|host|hostname|server|proxy)\\b");
    private static final Pattern LOCALHOST_PORT = Pattern.compile("(?i)\\b(localhost|\\[::1\\]):(\\d{1,5})\\b");
    private static final Pattern LOCAL_IP_PORT = Pattern.compile("\\b(?:127\\.0\\.0\\.1|0\\.0\\.0\\.0):\\d{1,5}\\b");
    private static final Pattern PORT_WORD = Pattern.compile("(?i)(\\b(?:port|puerto)\\s*[:=]?\\s*)(\\d{2,5})\\b");
    private static final Pattern VOICECHAT_OR_PACK = Pattern.compile("(?i)voice ?chat|resource ?pack|resourcepack");
    private static final Pattern COLON_PORT = Pattern.compile("(?<![\\d:]):(\\d{2,5})\\b");
    private static final Pattern IPV4 = Pattern.compile(
        "(?<![\\d.])(?:(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)(?::(\\d{1,5}))?(?![\\d.])");
    private static final Pattern IPV6_BRACKET = Pattern.compile(
        "(?i)\\[(?=[0-9a-f:]*::)[0-9a-f:]+\\](?::\\d{1,5})?|\\[(?:[0-9a-f]{1,4}:){7}[0-9a-f]{1,4}\\](?::\\d{1,5})?");
    private static final Pattern MOD_LIST_LINE = Pattern.compile(
        "^\\s*[-|\\\\ ]*[\\w.+-]+\\s+\\d+(?:\\.\\d+)+(?:\\+\\S+)?\\s*$");
    private static final Pattern NETWORK_CONTEXT = Pattern.compile(
        "(?i)(?:host|ip|address|server|connect|socket|bound|listen|peer|client|remote|local|http|url|api|endpoint|voice|proxy)");

    private static final Pattern ADAPTER_DESCRIPTION = Pattern.compile("(?i)(description=')[^']*(')");
    private static final Pattern ADAPTER_ICD_PATH = Pattern.compile("(?i)(openglIcdFilePath=')[^']*(')");
    private static final Pattern ADAPTER_ICD_VERSION = Pattern.compile("(?i)(openglIcdVersion=)[^,}\\s]+");
    private static final Pattern OPENGL_LINE = Pattern.compile(
        "(?i)^((?:\\[[^\\]]+\\] \\[[^\\]]+\\]:\\s*)?OpenGL (?:Vendor|Renderer|Version):\\s*).*$");
    private static final Pattern OPENAL_DEVICE = Pattern.compile("(?i)(OpenAL initialized on device\\s+).*$");
    private static final Pattern QUOTED_DEVICE = Pattern.compile("(?i)((?:audio device|microphone|device)\\s+')([^']*)(')");
    private static final Pattern OPENAL_SOFT = Pattern.compile("(?i)(OpenAL Soft on\\s+)[^'\\r\\n]+");
    private static final Pattern DRIVER_VERSION = Pattern.compile(
        "(?i)((?:driver|Driver)\\s*(?:version|Version)?\\s*[:=]\\s*)[^\\s,;]+");
    private static final Pattern GPU_INIT = Pattern.compile(
        "(?i)(\\bon\\s+)(?:AMD|ATI|NVIDIA|Intel|Mesa)[^\\r\\n]*?(?=\\s+with OpenGL)");
    private static final Pattern WITH_OPENGL = Pattern.compile("(?i)(\\bwith OpenGL\\s+).*$");

    private final PatternSet dropPatterns;
    private final PatternSet whitelist;
    private final List<Pattern> hiddenModPatterns;
    private final boolean hideSelf;
    private final boolean redactUserPaths;
    private final boolean redactIdentity;
    private final boolean redactNetwork;
    private final boolean hideHardware;

    private Scrubber(PatternSet dropPatterns, PatternSet whitelist, List<Pattern> hiddenModPatterns,
                     boolean hideSelf, boolean redactUserPaths, boolean redactIdentity, boolean redactNetwork,
                     boolean hideHardware) {
        this.dropPatterns = dropPatterns == null ? PatternSet.empty() : dropPatterns;
        this.whitelist = whitelist == null ? PatternSet.empty() : whitelist;
        this.hiddenModPatterns = hiddenModPatterns == null ? List.of() : List.copyOf(hiddenModPatterns);
        this.hideSelf = hideSelf;
        this.redactUserPaths = redactUserPaths;
        this.redactIdentity = redactIdentity;
        this.redactNetwork = redactNetwork;
        this.hideHardware = hideHardware;
    }

    public static Scrubber empty() {
        return new Scrubber(PatternSet.empty(), PatternSet.empty(), List.of(), false, false, false, false, false);
    }

    public static Scrubber compile(ScrubConfig config, Consumer<String> warnings) {
        return compile(config, warnings, null);
    }

    public static Scrubber compile(ScrubConfig config, Consumer<String> warnings, Function<String, String> modNameResolver) {
        if (config == null) {
            return empty();
        }
        PatternSet drops = PatternSet.compile(config, warnings);
        PatternSet whitelist = PatternSet.compileWhitelist(config, warnings);
        return new Scrubber(drops, whitelist, compileHiddenMods(config, warnings, modNameResolver), config.hideSelf,
            config.redactUserPaths, config.redactIdentity, config.redactNetwork, config.hideHardware);
    }

    private static List<Pattern> compileHiddenMods(ScrubConfig config, Consumer<String> warnings,
                                                   Function<String, String> modNameResolver) {
        if (config.hiddenMods == null || config.hiddenMods.isEmpty()) {
            return List.of();
        }
        Set<String> seen = new LinkedHashSet<>();
        for (String raw : config.hiddenMods) {
            if (raw == null || raw.trim().isEmpty()) {
                if (warnings != null) {
                    warnings.accept("hiddenMods: empty mod id skipped");
                }
                continue;
            }
            String id = raw.trim();
            addModPattern(seen, id);
            if (modNameResolver != null) {
                try {
                    addModPattern(seen, modNameResolver.apply(id));
                } catch (RuntimeException ignored) {
                    // display names are optional
                }
            }
        }
        int flags = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
        List<Pattern> compiled = new ArrayList<>();
        for (String regex : seen) {
            try {
                compiled.add(Pattern.compile(regex, flags));
            } catch (RuntimeException e) {
                if (warnings != null) {
                    warnings.accept("hiddenMods: invalid mod pattern '" + regex + "' skipped");
                }
            }
        }
        return compiled;
    }

    private static void addModPattern(Set<String> out, String text) {
        if (text == null) {
            return;
        }
        StringBuilder regex = new StringBuilder();
        for (String part : text.trim().split("[^A-Za-z0-9]+")) {
            if (part.isEmpty()) {
                continue;
            }
            if (regex.length() > 0) {
                regex.append("[-_\\s]*");
            }
            regex.append(Pattern.quote(part));
        }
        if (regex.length() > 0) {
            out.add(regex.toString());
        }
    }

    public boolean matchesHiddenMod(String text) {
        if (text == null || text.isEmpty() || hiddenModPatterns.isEmpty()) {
            return false;
        }
        for (Pattern pattern : hiddenModPatterns) {
            if (pattern.matcher(text).find()) {
                return true;
            }
        }
        return false;
    }

    public PatternSet patterns() {
        return dropPatterns;
    }

    public boolean hasRedaction() {
        return redactUserPaths || redactIdentity || redactNetwork || hideHardware;
    }

    public boolean isEmpty() {
        return dropPatterns.isEmpty() && !hasRedaction() && hiddenModPatterns.isEmpty();
    }

    public record Result(String text, boolean changed, int removedLines, int redactedLines) {
    }

    public record PreviewLine(String original, String scrubbed, boolean dropped) {
    }

    private boolean shouldDropLine(String line) {
        if (hideSelf && SELF.matcher(line).find()) {
            return true;
        }
        if (matchesHiddenMod(line)) {
            return true;
        }
        if (whitelist.matches(line)) {
            return false;
        }
        return dropPatterns.matches(line);
    }

    public boolean matchesDropRecord(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        for (String raw : splitLinesWithEndings(text)) {
            if (shouldDropLine(stripEnding(raw))) {
                return true;
            }
        }
        return false;
    }

    public int lineCount(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        return splitLinesWithEndings(text).size();
    }

    public Result scrub(String text, ScrubStats stats) {
        if (text == null || text.isEmpty()) {
            return new Result(text == null ? "" : text, false, 0, 0);
        }
        if (isEmpty()) {
            return new Result(text, false, 0, 0);
        }

        List<String> lines = splitLinesWithEndings(text);
        if (lines.isEmpty()) {
            return new Result(text, false, 0, 0);
        }

        List<List<String>> records = groupRecords(lines);
        StringBuilder out = new StringBuilder(text.length());
        boolean changed = false;
        int removedLines = 0;
        int redactedLines = 0;

        for (List<String> record : records) {
            if (isRecordDropped(record)) {
                changed = true;
                removedLines += record.size();
                if (stats != null) {
                    stats.add(ScrubStats.Category.DROPPED, record.size());
                }
                continue;
            }
            for (String raw : record) {
                String content = stripEnding(raw);
                if (whitelist.matches(content)) {
                    out.append(raw);
                    continue;
                }
                String redacted = redactLine(content, stats);
                if (!redacted.equals(content)) {
                    changed = true;
                    redactedLines++;
                    out.append(redacted).append(raw.substring(content.length()));
                } else {
                    out.append(raw);
                }
            }
        }

        if (!changed) {
            return new Result(text, false, 0, 0);
        }
        return new Result(out.toString(), true, removedLines, redactedLines);
    }

    public Result redactBody(String text, ScrubStats stats) {
        if (text == null || text.isEmpty() || !hasRedaction()) {
            return new Result(text == null ? "" : text, false, 0, 0);
        }
        List<String> lines = splitLinesWithEndings(text);
        if (lines.isEmpty()) {
            return new Result(text, false, 0, 0);
        }
        StringBuilder out = new StringBuilder(text.length());
        boolean changed = false;
        int redactedLines = 0;
        for (String raw : lines) {
            String content = stripEnding(raw);
            if (whitelist.matches(content)) {
                out.append(raw);
                continue;
            }
            String redacted = redactLine(content, stats);
            if (!redacted.equals(content)) {
                changed = true;
                redactedLines++;
                out.append(redacted).append(raw.substring(content.length()));
            } else {
                out.append(raw);
            }
        }
        if (!changed) {
            return new Result(text, false, 0, 0);
        }
        return new Result(out.toString(), true, 0, redactedLines);
    }

    public List<PreviewLine> preview(String text, int maxEntries) {
        List<PreviewLine> result = new ArrayList<>();
        if (text == null || text.isEmpty() || isEmpty() || maxEntries <= 0) {
            return result;
        }
        List<List<String>> records = groupRecords(splitLinesWithEndings(text));
        for (List<String> record : records) {
            if (result.size() >= maxEntries) {
                break;
            }
            if (isRecordDropped(record)) {
                for (String raw : record) {
                    if (result.size() >= maxEntries) {
                        break;
                    }
                    String content = stripEnding(raw);
                    result.add(new PreviewLine(content, "", true));
                }
                continue;
            }
            for (String raw : record) {
                if (result.size() >= maxEntries) {
                    break;
                }
                String content = stripEnding(raw);
                if (whitelist.matches(content)) {
                    continue;
                }
                String redacted = redactLine(content, null);
                if (!redacted.equals(content)) {
                    result.add(new PreviewLine(content, redacted, false));
                }
            }
        }
        return result;
    }

    private String redactLine(String line, ScrubStats stats) {
        if (line == null || line.isEmpty() || !hasRedaction()) {
            return line;
        }
        String current = line;
        if (redactUserPaths) {
            String next = USER_PATH.matcher(current).replaceAll("$1<user>");
            next = SHORT_USER.matcher(next).replaceAll("<user>");
            if (!next.equals(current)) {
                current = next;
                addStat(stats, ScrubStats.Category.PATHS);
            }
        }
        if (redactIdentity) {
            String next = UUID.matcher(current).replaceAll("<uuid>");
            next = SETTING_USER.matcher(next).replaceAll("$1<player>");
            next = LOGGED_IN.matcher(next).replaceAll("$1<player>");
            next = SESSION_NAME.matcher(next).replaceAll("$1<session>");
            next = VOICECHAT_NAME.matcher(next).replaceAll("$1<player>");
            if (!next.equals(current)) {
                current = next;
                addStat(stats, ScrubStats.Category.IDENTITY);
            }
        }
        if (redactNetwork) {
            String next = redactNetwork(current);
            if (!next.equals(current)) {
                current = next;
                addStat(stats, ScrubStats.Category.NETWORK);
            }
        }
        if (hideHardware) {
            String next = redactHardware(current);
            if (!next.equals(current)) {
                current = next;
                addStat(stats, ScrubStats.Category.HARDWARE);
            }
        }
        return current;
    }

    private static void addStat(ScrubStats stats, ScrubStats.Category category) {
        if (stats != null) {
            stats.add(category, 1);
        }
    }

    private static String redactNetwork(String line) {
        boolean networkContext = NETWORK_WORD.matcher(line).find();
        boolean codeLine = STACK_OR_EXCEPTION.matcher(line).find();
        String s = URL.matcher(line).replaceAll("<url>");
        s = DOMAIN_PORT.matcher(s).replaceAll("<host>:<port>");
        s = LOCALHOST_PORT.matcher(s).replaceAll("$1:<port>");
        s = LOCAL_IP_PORT.matcher(s).replaceAll("<ip>:<port>");
        s = PORT_WORD.matcher(s).replaceAll("$1<port>");
        if (VOICECHAT_OR_PACK.matcher(s).find()) {
            s = COLON_PORT.matcher(s).replaceAll(":<port>");
        }
        s = redactIpv4(s);
        s = IPV6_BRACKET.matcher(s).replaceAll("<ip>");
        if (networkContext && !codeLine) {
            s = DOMAIN.matcher(s).replaceAll("<host>");
        }
        return s;
    }

    private static String redactIpv4(String line) {
        if (MOD_LIST_LINE.matcher(line).matches()) {
            return line;
        }
        Matcher matcher = IPV4.matcher(line);
        StringBuilder out = new StringBuilder();
        int last = 0;
        boolean changed = false;
        while (matcher.find()) {
            String port = matcher.group(1);
            boolean replace;
            if (port != null) {
                replace = true;
            } else {
                int from = Math.max(0, matcher.start() - 48);
                String prefix = line.substring(from, matcher.start());
                replace = NETWORK_CONTEXT.matcher(prefix).find();
                if (replace && matcher.end() < line.length()) {
                    char next = line.charAt(matcher.end());
                    if (next == '+' || next == '.' || Character.isLetterOrDigit(next)) {
                        replace = false;
                    }
                }
            }
            if (!replace) {
                continue;
            }
            out.append(line, last, matcher.start());
            out.append(port != null ? "<ip>:<port>" : "<ip>");
            last = matcher.end();
            changed = true;
        }
        if (!changed) {
            return line;
        }
        out.append(line, last, line.length());
        return out.toString();
    }

    private static String redactHardware(String line) {
        String s = ADAPTER_DESCRIPTION.matcher(line).replaceAll("$1<gpu>$2");
        s = ADAPTER_ICD_PATH.matcher(s).replaceAll("$1<icd>$2");
        s = ADAPTER_ICD_VERSION.matcher(s).replaceAll("$1<version>");
        s = OPENGL_LINE.matcher(s).replaceAll("$1<hardware>");
        s = OPENAL_DEVICE.matcher(s).replaceAll("$1<audio-device>");
        s = QUOTED_DEVICE.matcher(s).replaceAll("$1<audio-device>$3");
        s = OPENAL_SOFT.matcher(s).replaceAll("$1<audio-device>");
        s = DRIVER_VERSION.matcher(s).replaceAll("$1<version>");
        s = GPU_INIT.matcher(s).replaceAll("$1<gpu>");
        s = WITH_OPENGL.matcher(s).replaceAll("$1<opengl>");
        return s;
    }

    private static List<List<String>> groupRecords(List<String> lines) {
        List<List<String>> records = new ArrayList<>();
        List<String> current = null;
        boolean seenHeader = false;
        for (String raw : lines) {
            if (HEADER.matcher(stripEnding(raw)).find()) {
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
        return records;
    }

    private boolean isRecordDropped(List<String> record) {
        for (String raw : record) {
            if (shouldDropLine(stripEnding(raw))) {
                return true;
            }
        }
        return false;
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
