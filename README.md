<p align="center"><img src="assets/logo.png" alt="LogScrubber logo" width="320"></p>

# LogScrubber

A small client-side Fabric mod for Minecraft 1.21.11 that removes configured strings from Minecraft's log files: live from `logs/latest.log` and, on normal shutdown, from archived `logs/*.log.gz` and `logs/*.log` files.

No Fabric API, Meteor Client or other runtime dependencies are required.

## Features

- **Live filter:** hooks the vanilla `File` Log4j appender at `preLaunch` and returns `DENY` for matching events before they reach `latest.log`. The console is left untouched.
- **Clean shutdown:** on normal client exit, scrubs `logs/latest.log`, `logs/*.log.gz` and `logs/*.log`. Files are only rewritten when something actually changes.
- **Hides LogScrubber itself by default:** `hideSelf` removes the `logscrubber` entry and mod count from Mod Menu (when Mod Menu is installed), the Fabric Loader startup mod-list lines, and LogScrubber's own log lines. No Mod Menu dependency; the compatibility hook is optional and safe when Mod Menu is absent.
- **Simple config:** two flat lists, `literal` and `regex`, in `config/logscrubber.json`. If Mod Menu is installed, LogScrubber also adds a settings screen with ON/OFF toggles for `enabled`, `caseInsensitive` and `hideSelf`.
- **Safe by default:** excluded files are never touched, malformed config is never overwritten, and a corrupt `.log.gz` is skipped without stopping the rest.

## Install

1. Use Fabric Loader `0.19.3` or newer on Minecraft `1.21.11` with Java 21.
2. Drop `logscrubber-1.0.0.jar` into the instance's `mods` folder.
3. Launch the game once. LogScrubber creates `config/logscrubber.json` with defaults.
4. Edit the config and restart the game.

LogScrubber is a normal Fabric mod, not a Meteor addon. It can be used with or without Meteor Client.

### In-game settings (optional)

Because `hideSelf` is `true` by default, LogScrubber does not appear in Mod Menu by default. To use its settings screen, first set `"hideSelf": false` in `config/logscrubber.json` and restart once. After that, open the mods list, select LogScrubber and open its settings to toggle `Mod enabled`, `Case insensitive` and `Hide LogScrubber`. Toggles save to `config/logscrubber.json` immediately and apply after restarting the game. If you turn `Hide LogScrubber` on, the entry disappears from Mod Menu again on the next restart; the JSON file always works. Lists stay editable only in the JSON file. If the JSON is malformed, the screen shows an error instead of overwriting it.

LogScrubber was tested with Meteor Client (plus Meteor+, Meteor Rejects, Meteorist, TrouserStreak/Baritone), Wurst, Asteroid, Box Client, FireClient, NiceWurst and Optix Client, and with Mod Menu installed and absent.

## Configuration

`config/logscrubber.json`:

```json
{
  "enabled": true,
  "caseInsensitive": true,
  "hideSelf": true,
  "literal": [
    "meteor-client",
    "ClientCheats",
    "Meteor",
    "clientcheats",
    "meteorplus",
    "Meteor+",
    "meteor-rejects",
    "Meteor Rejects",
    "meteorist",
    "TrouserStreak",
    "streak-addon",
    "pwn.noobs.trouserstreak",
    "baritone",
    "wurst",
    "Wurst Client",
    "net.wurstclient",
    "liquidbounce",
    "LiquidBounce",
    "net.ccbluex.liquidbounce",
    "bleachhack",
    "BleachHack",
    "org.bleachhack",
    "thunderhack",
    "ThunderHack",
    "thunder.hack",
    "asteroid",
    "boxclient",
    "Box Client",
    "fireclient",
    "FireClient",
    "optixclient",
    "Optix Client",
    "[Optix]"
  ],
  "regex": []
}
```

| Field | Default | What it does |
|---|---|---|
| `enabled` | `true` | Master switch. When `false`, LogScrubber does nothing. |
| `caseInsensitive` | `true` | Ignore case for both pattern lists. |
| `hideSelf` | `true` | Always hide LogScrubber itself: Mod Menu entry and mod count, Fabric Loader startup mod-list lines, and any log line containing `logscrubber`. It ignores `caseInsensitive`. |
| `literal` | list above | Plain substrings. Anywhere a string appears on a line, that line (or whole log event) is removed. Regex characters such as `+` or `.` are treated literally. |
| `regex` | `[]` | Java regular expressions, tested against each log line with `find()`. Invalid expressions are skipped with a warning. |

### How to add a pattern

- To hide a word or mod name, add it to `literal`:
  `"my-mod-id"`
- To hide a pattern, add it to `regex`:
  `"my-mod[-_]?(client|addon)"`
- To show LogScrubber again in logs and Mod Menu, set `"hideSelf": false`.

### Matching rules

- Matching is **per log event**, not per individual line: if any line of a multi-line stack trace matches, the whole event is removed. This keeps the log identical to what the live `DENY` filter would have written.
- With `regex`, `^` and `$` match the start and end of each line.
- A missing config is created automatically. Invalid JSON or a config with no usable patterns and `hideSelf: false` disables filtering and cleanup for that session without overwriting the file.
- Invalid regex entries, unknown field names (for example `"regexp"` instead of `"regex"`) and other config problems are logged as `Config warning: ...` and skipped, so one typo does not disable the rest. These warnings do not mention `logscrubber` and stay visible in the log even with `hideSelf: true`.
- Config is read at startup; restart after editing it. Mod Menu hiding also happens at startup.

## How Minecraft logs work

Minecraft 1.21.11 uses Log4j2 with this configuration (from `com.mojang:logging`):

```xml
<RollingRandomAccessFile name="File" fileName="logs/latest.log"
    filePattern="logs/%d{yyyy-MM-dd}-%i.log.gz">
  <PatternLayout pattern="[%d{HH:mm:ss}] [%t/%level]: %msg{nolookups}%n" />
  <Policies>
    <TimeBasedTriggeringPolicy />
    <OnStartupTriggeringPolicy />
  </Policies>
</RollingRandomAccessFile>
```

What this means in practice:

- File lines look like `[12:03:47] [Render thread/INFO]: message`.
- Levels are `TRACE`, `DEBUG`, `INFO`, `WARN`, `ERROR` and `FATAL` (root level is `INFO`).
- Exceptions are multi-line events: the header is followed by lines such as `java.lang.RuntimeException: ...`, `\tat ...`, `Caused by: ...` and `... N more`. LogScrubber groups those continuation lines with their header.
- On the next startup, the previous `latest.log` is rolled into a gzip file named `logs/YYYY-MM-DD-N.log.gz`.
- Other appenders (console `SysOut`, `ServerGuiConsole` and the Tracy listener) receive the same events; the live filter is attached only to the `File` appender.
- Fabric Loader writes its banner, mod list and some dependency warnings **before** mod entrypoints such as `preLaunch` run. Those lines cannot be blocked live; the shutdown cleanup removes them.
- Line endings can be CRLF or LF depending on the writer; LogScrubber preserves the original endings of every line it keeps.
- Out of scope and never modified by LogScrubber: `hs_err_pid*.log`, `debug.log`, `crash-reports/`, launcher logs and server logs.

### If Minecraft crashes

- In 1.21.11 an uncaught client crash logs the exception through Log4j (the live filter still applies to matching events), writes a report to `crash-reports/crash-YYYY-MM-DD_HH.MM.SS-client.txt`, prints the report to standard output/launcher console and exits with code `-1`. There is no in-game crash screen in this version.
- Fabric API's `fabric-crash-report-info-v1` adds a `Fabric Mods` section to crash reports, and some clients (for example Meteor Client) add their own sections listing active modules.
- The shutdown cleanup runs from `Minecraft.close()`, which is not called on a crash or forced kill. In that case startup mod-list lines stay in `latest.log` and older/rolled logs are not scrubbed.
- LogScrubber does not edit `crash-reports/`, `hs_err_pid*.log`, `debug.log` or launcher logs, so crash reports can still show configured mod names. Delete them manually if needed.

### Log files at a glance

| Path | What it is | LogScrubber behavior |
|---|---|---|
| `logs/latest.log` | Current session, plain text, Log4j pattern above. Rolled at next startup. | Filtered live after `preLaunch`; scrubbed again on normal shutdown. |
| `logs/YYYY-MM-DD-N.log.gz` | Previous session rolled by Log4j and compressed with gzip. | Scrubbed on normal shutdown (only rewritten if something changed). |
| `logs/*.log` | Other plain log files in `logs/`. | Scrubbed on normal shutdown, except `debug.log` and `hs_err_pid*.log`. |
| `logs/*.log.gz` | Other gzip log files in `logs/`. | Scrubbed on normal shutdown, except `debug.log.gz`. Corrupt archives are left untouched. |
| `logs/debug.log`, `logs/hs_err_pid*.log` | Diagnostic logs some setups create; `hs_err_pid*` is the JVM fatal error log. | Never modified. |
| `crash-reports/`, launcher logs | Crash reports and PrismLauncher logs outside the instance's `logs/`. | Never modified. |

## Limits

- A crash or forced kill skips the shutdown cleanup. Lines written after `preLaunch` were still filtered live, but earlier startup lines (banner and mod list) remain.
- Only `logs/latest.log`, `logs/*.log.gz` and `logs/*.log` are touched. Crash reports, JVM crash files, launcher logs and telemetry are not.
- The live filter targets `latest.log`; the console and PrismLauncher's console capture continue to show matching lines.
- `hideSelf` hides the Mod Menu entry, mod count and log lines. It does not delete the jar or hide LogScrubber from mod-specific lists other than Mod Menu (vanilla Minecraft has no in-game mods list).
- Jars, config files and other client-side files are not hidden by this mod.

## Build

Requirements: JDK 21 and network access for the Gradle wrapper and Fabric Loom dependencies.

```bash
./gradlew test build
```

The mod jar is written to `build/libs/logscrubber-1.0.0.jar`. Tests use JUnit 5 and cover config parsing, literal/regex matching, self-hiding, log-event grouping, filtering and file cleanup (plain logs, gzip logs, excluded files, corrupt archives and idempotency).

Build stack: Fabric Loom `1.17.21` (remap) + Gradle `9.9.4`, Minecraft `1.21.11`, official Mojang mappings, Fabric Loader `0.20.1`.

## Project layout

```
src/main/java/dev/logscrubber/
  LogScrubberMod.java          preLaunch entrypoint and cleanup state
  config/                      flat JSON config and loader
  match/                       compiled literal/regex pattern set
  log4j/                       File appender hook and DENY filter
  clean/                       log-event scrubber and file/gzip cleaner
src/client/java/...            client entrypoint, Mod Menu settings screen + optional mixins/plugin
src/main/resources/            fabric.mod.json and mod icon
assets/                        logo.svg, logo.png, icon.svg, icon.png
```

## License

MIT
