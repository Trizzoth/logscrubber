<p align="center"><img src="assets/logo.png" alt="LogScrubber logo" width="320"></p>

# LogScrubber

A small client-side Fabric mod for Minecraft 1.21.11 that filters and redacts Minecraft's log files: live from `logs/latest.log` before each line is written to disk, and on normal shutdown from archived `logs/*.log.gz`, `logs/*.log` and (optionally) `crash-reports/*.txt`.

No Fabric API, Meteor Client or other runtime dependencies are required.

Built for all players: use it to keep logs clean before sharing them with server staff, mod authors or bug reports. Default hidden-mod ids only match when those mods are actually installed, so a normal setup is unaffected; every hide/show choice is configurable in the Hidden Mods screen.

[![Build](https://github.com/Trizzoth/logscrubber/actions/workflows/build.yml/badge.svg)](https://github.com/Trizzoth/logscrubber/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/Trizzoth/logscrubber)](https://github.com/Trizzoth/logscrubber/releases/latest)
[![Minecraft 1.21.11](https://img.shields.io/badge/Minecraft-1.21.11-green.svg)](#install)
[![Fabric Loader 0.19.3+](https://img.shields.io/badge/Fabric%20Loader-0.19.3%2B-blue.svg)](#install)
[![Java 21](https://img.shields.io/badge/Java-21-orange.svg)](#install)
[![License MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)
[![Ko-fi](https://img.shields.io/badge/Ko--fi-Support%20LogScrubber-ff5f5f5f?logo=ko-fi&logoColor=white)](https://ko-fi.com/trizzoth)

> **Default behavior:** live filtering is ON and all four privacy redactions are OFF. `hideSelf` defaults to `false` (not hidden), so LogScrubber **appears in Mod Menu by default** when Mod Menu is installed. It only disappears from Mod Menu after you turn on **Hide self** (or apply the **Ghost** profile, which sets `hideSelf: true`) and restart once.

## Features

- **Real-time filter (default ON):** scrubs both the vanilla `File` Log4j appender (`latest.log`) and the console `SysOut` appender shown in PrismLauncher and the launcher console. Matching log events are dropped before they reach either output, and restored events have their message, stack trace and thread name redacted before writing. Fabric Loader's `Loading N mods` block and `Reloading ResourceManager` line are scrubbed entry-by-entry/token-by-token: hidden mods and their nested library entries disappear while the rest stays, and the mod count is recalculated, so the file looks like those mods were never installed instead of having obvious gaps. At `preLaunch` it also rewrites the already-written startup banner/mod list in `latest.log` in place through the appender's own file handle, so while you are playing the file is already clean. Because cleanup happens before disk, the cleaned result survives ALT+F4, crashes and forced kills.
- **Clean shutdown:** on normal client exit, rewrites `logs/latest.log`, `logs/*.log.gz` and `logs/*.log` with the same rules. Files are only rewritten when something changes. Log files and gzip archives are never deleted: Minecraft's rolled `logs/YYYY-MM-DD-N.log.gz` files stay in `logs/` and are cleaned in place.
- **Optional redaction categories (all OFF by default):**
  - `redactUserPaths`: replaces `C:\Users\<name>\...` and short names such as `EXAMPLE~1` with `C:\Users\<user>\...`.
  - `redactIdentity`: hides the nick, UUID and session name in `Setting user:`, `logged in`, session and `[voicechat]` lines, including UUIDs in audio-channel thread names.
  - `redactNetwork`: hides URLs (including mod API addresses), external `IP:port`, `host:port`, local ports, `port N` values and resource-pack / voicechat addresses, while leaving mod version numbers alone.
  - `hideHardware`: hides GPU descriptions, OpenGL ICD paths and versions, `OpenGL Vendor/Renderer/Version` lines, audio device names and driver versions. Audio devices are hidden in OpenAL and voicechat lines.
- **Profiles:** `default` turns everything back to defaults, `daily` turns on user paths and identity/UUID only (it does not redact common network/hardware data), `privacy` turns on all four redaction categories plus crash report scrubbing, and `ghost` (for cheat clients) turns on only `liveFilter`, `stats`, `scrubCrashReports` and `hideSelf` with all redactions OFF, so the log looks normal when shared with staff. `custom` keeps the individual toggles. Old `support` configs are read as `privacy`.
- **Export filtered log:** the settings screen has an **Export** button that writes a fully filtered copy to `logs/latest-clean.log` without touching `latest.log`, using the rules currently saved in the config (matching Preview). `latest.log` itself is already kept clean by the live filter; the exported copy applies every rule again to the whole file.
- **Preview screen:** shows which lines would be dropped or redacted, with colored rows and a source toggle between `logs/latest.log` and a built-in sample. If `latest.log` has no censored lines yet, it opens on the sample so the preview is never blank.
- **Hide mods screen:** the **Mods (N)** button opens a searchable picker with all loaded mods. Select any mod (for example `opsec`) to hide its lines from `latest.log`, the console output, rolled logs, exports and crash reports; the selection is saved in `hiddenMods`. OpSec, ExploitPreventer, UI Utils, the known cheat clients, common cheat addons (TrouserStreak, Exploit Addon Public, Glazed), Minescript and DonutAH are hidden by default; deselect them to show them again. Minescript and DonutAH are hidden because their orphan mixin lines, API URL and bare debug values otherwise look suspicious in a shared log. Hidden mods are removed from the Fabric mod list and ResourceManager list without leaving gaps. Mods hidden here are not removed from Mod Menu. The **Mods (N)** button and picker count only hidden mods that are actually installed; default ids for mods you do not have stay in `hiddenMods` but do nothing and do not inflate the count.
- **Stats:** per-category counters (dropped, paths, identity, network, hardware) shown on the settings and preview screens. Disable with `stats: false`.
- **Whitelist:** regex rules that keep useful diagnostic lines from being dropped, such as mixin warnings or mod versions. Whitelisted lines are still redacted when a redaction category matches them, so the default `Reference map ... could not be read` whitelist keeps the warning but still hides user paths in it. `hideSelf` and `hiddenMods` always drop matching lines even when whitelisted.
- **Crash reports (default OFF; ON in `privacy` and `ghost`):** when `scrubCrashReports` is enabled, crash reports written to `crash-reports/*.txt` are scrubbed immediately after saving, existing reports are scrubbed at startup, and they are scrubbed again on normal shutdown. Lines from `hiddenMods` are dropped there too.
- **Languages:** the screens are available in English, Español and Português (Brasil). A small language button in the top-right corner of every LogScrubber screen cycles the language and saves `language` in the config. It only changes LogScrubber's own UI, not Minecraft's language or the logs.
- **Mod Menu logo and settings:** the mod icon is declared in `fabric.mod.json` (`assets/logscrubber/icon.png`) so Mod Menu shows it. With Mod Menu installed, LogScrubber appears in the mods list by default and its screens use a dark framed panel with accent bars, custom styled buttons, colored ON/OFF toggles, profile presets (Default, Daily, Privacy, Ghost), Preview, Export, Mods (N) and Done; the Hidden Mods picker uses custom mod cards with `SHOWN` / `HIDDEN` badges. Changes save immediately and apply after restarting the game.
- **Informational screens:** while `hideSelf` is OFF, the settings screen shows "hideSelf is OFF: turn it ON to hide LogScrubber". Turning `hideSelf` ON opens an info screen telling the player that Minecraft must be restarted and how to turn it back off by editing `config/logscrubber.json` (since the entry disappears from Mod Menu after restart).
- **Hide LogScrubber itself (`hideSelf`, default OFF):** removes the `logscrubber` entry and mod count from Mod Menu (when Mod Menu is installed), the Fabric Loader startup mod-list lines, and LogScrubber's own log lines. No Mod Menu dependency; the compatibility hook is optional and safe when Mod Menu is absent.
- **Safe config:** malformed config is never overwritten, corrupt `.log.gz` files are skipped, and excluded files are never touched.

## Install

1. Use Fabric Loader `0.19.3` or newer on Minecraft `1.21.11` with Java 21. Mod Menu is optional but recommended for the in-game settings screens.
2. Drop `logscrubber-1.0.10.jar` into the instance's `mods` folder.
3. Launch the game once. LogScrubber creates `config/logscrubber.json` with defaults and appears in Mod Menu (unless you later enable `hideSelf`).
4. Edit the config and restart the game, or use the Mod Menu settings screen.

LogScrubber is a normal Fabric mod, not a Meteor addon. It can be used with or without Meteor Client.

### In-game settings (Mod Menu)

Open the mods list, select LogScrubber and open its settings. The screen has:

- Section **GENERAL** toggles: **Mod enabled**, **Case insensitive**, **Live filter**, **Hide self**, **Crash reports**.
- Section **PRIVACY & REDACTION** toggles: **User paths**, **Identity**, **IPs/ports**, **Hardware**, **Stats**. Toggling a profile-controlled setting switches the profile to `custom`.
- Profile presets: **Default** (reset toggles to defaults), **Daily** (paths + identity/UUID only), **Privacy** (all redactions + crash report scrubbing), **Ghost** (for cheat clients: live filter, stats, crash reports and `hideSelf` ON; all redactions OFF so logs look normal to staff; restart required). When Ghost is active the screen shows a notice saying it is the cheat-client profile.
- **Preview**: opens a paged, color-coded screen listing dropped/redacted lines (`DROP`, `- original`, `+ redacted`), with a source toggle between `latest.log` and the built-in sample, plus stats counters.
- **Export**: writes the fully filtered `logs/latest-clean.log` and reports removed/redacted line counts.
- **Mods (N)**: opens the Hidden Mods picker with a stylized search field, two-column mod cards showing `SHOWN` / `HIDDEN` pill badges and color-coded borders, Prev/Next/Clear/Back custom buttons, page and hidden-count pills, and immediate saving of `hiddenMods`. After a change the screen shows `Config saved - restart Minecraft to apply`; the live filter picks up `hiddenMods` only after a restart.
- **Done**: returns to the mods list.

Toggles save to `config/logscrubber.json` immediately. Runtime behavior (live filter, redaction, crash reports, stats) applies after restarting the game. Turning **Hide LogScrubber** ON opens an info screen explaining the restart requirement. After restarting with `hideSelf: true`, LogScrubber is absent from Mod Menu and its log lines are dropped; to show it again, edit `config/logscrubber.json` and set `"hideSelf": false`, then restart. If the JSON is malformed, the screen shows an error instead of overwriting it.
### Ghost / stealth setup

For a clean log when sharing it (for example on a cheat-friendly server):

1. Open the settings screen and choose **Ghost** (or set `"profile": "ghost"` in `config/logscrubber.json`). Ghost enables `liveFilter`, `stats`, `scrubCrashReports` and `hideSelf`, and leaves all four redaction categories OFF so the log looks normal.
2. Open **Mods (N)** and hide any client or addon not already covered by `literal` (for example `opsec`, `exploitpreventer`, `ui_utils` or the client you use).
3. Restart Minecraft once. `hideSelf` only takes effect after a restart; LogScrubber then disappears from Mod Menu and its own lines are removed from logs and crash reports.
4. Optional: press **Export** to write a filtered `logs/latest-clean.log` copy without touching `latest.log`.


LogScrubber was tested with Meteor Client (plus Meteor+, Meteor Rejects, Meteorist, TrouserStreak/Baritone), Wurst, Asteroid, Box Client, FireClient, NiceWurst and Optix Client, and with Mod Menu 17.0.1 installed (show and hideSelf paths) and absent. It was also verified alongside OpSec, ExploitPreventer and UI Utils.

## Configuration

`config/logscrubber.json` defaults:

```json
{
  "configVersion": 4,
  "enabled": true,
  "language": "en_us",
  "caseInsensitive": true,
  "hideSelf": false,
  "liveFilter": true,
  "redactUserPaths": false,
  "redactIdentity": false,
  "redactNetwork": false,
  "hideHardware": false,
  "scrubCrashReports": false,
  "stats": true,
  "profile": "custom",
  "hiddenMods": [
    "opsec",
    "exploitpreventer",
    "ui_utils",
    "meteor-client",
    "meteorplus",
    "meteor-rejects",
    "meteorist",
    "baritone",
    "streak-addon",
    "exploit-addon-public",
    "glazed",
    "minescript",
    "donutah",
    "wurst",
    "liquidbounce",
    "bleachhack",
    "thunderhack",
    "asteroid",
    "autism",
    "boxclient",
    "fireclient",
    "optixclient"
  ],
  "whitelist": [
    "Reference map .* could not be read"
  ],
  "literal": [
    "Protecting against: TrackPack",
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
    "autism",
    "boxclient",
    "Box Client",
    "fireclient",
    "FireClient",
    "optixclient",
    "Optix Client",
    "[Optix]",
    "nether-pathfinder",
    "PantsMod",
    "Reflections took",
    "seedcrackerx-api",
    "Failed to load system font",
    "Registering custom factories...",
    "Registering modules...",
    "Registering commands...",
    "Registering HUD text presets...",
    "saving seeds..."
  ],
  "regex": [
    "Latest version: \\S+ Current version: \\S+",
    "Found \\d+ font families\\.",
    "\\]: Loading$",
    "\\]: Loaded in \\d+ milliseconds$",
    "\\]: Saving$",
    "\\]: (?:All|Blacklist|true|false|-?\\d+(?:\\.\\d+)?|\\[\\])$"
  ]
}
```

| Field | Default | What it does |
|---|---|---|
| `configVersion` | `4` | Internal config schema version. Configs without it or from 1.0.9 or older (version < 4) get the current default hidden mods, literal entries and regexes merged once on load; saved configs include it. |
| `enabled` | `true` | Master switch. When `false`, LogScrubber does nothing. |
| `language` | `"en_us"` | UI language: `"en_us"`, `"es_es"` or `"pt_br"`. Changed from the language button in the top-right corner of each screen; unknown values fall back to `en_us`. |
| `caseInsensitive` | `true` | Ignore case for pattern lists and whitelist regexes. |
| `hideSelf` | `false` | Hide LogScrubber itself: Mod Menu entry and mod count, Fabric Loader startup mod-list lines, and any log line containing `logscrubber`. It ignores `caseInsensitive` and cannot be bypassed by the whitelist. |
| `liveFilter` | `true` | Drop and redact each event before it is written to `latest.log`. When `false`, files are only cleaned on normal shutdown. |
| `redactUserPaths` | `false` | Replace Windows user paths and 8.3 short names (`EXAMPLE~1`) with `<user>`. |
| `redactIdentity` | `false` | Hide nick, UUID and session name in `Setting user:`, `logged in`, session and `[voicechat]` lines. |
| `redactNetwork` | `false` | Hide URLs, external IPs with ports, `host:port`, local ports, `port N`, and mod API hosts. Version strings like `1.6.0.1` and `.java:123` stack frames are left alone. |
| `hideHardware` | `false` | Hide GPU/audio device names, OpenGL ICD paths and versions, OpenGL Vendor/Renderer/Version lines and driver versions. |
| `scrubCrashReports` | `false` | Apply the same rules to `crash-reports/*.txt`, immediately when saved, at startup for existing reports, and on normal shutdown. |
| `stats` | `true` | Keep per-category counters for the settings and preview screens. |
| `profile` | `"custom"` | `"custom"` uses the toggles above; `"default"` resets toggles to defaults; `"daily"` forces user paths + identity ON and everything else OFF; `"privacy"` forces all four redactions and crash report scrubbing ON; `"ghost"` (for cheat clients) turns on `liveFilter`, `stats`, `scrubCrashReports` and `hideSelf` and turns all four redactions OFF; legacy `"support"` maps to `privacy`. Selecting a profile in JSON overrides the toggles at load. |
| `hiddenMods` | default list above | Mod ids (for example `"opsec"`, `"exploitpreventer"`, `"ui_utils"`, `"autism"` or `"fabric-api"`) whose lines are dropped from logs, exports and crash reports. Common cheat/stealth mods (OpSec, ExploitPreventer, UI Utils, the known cheat clients and common cheat addons such as TrouserStreak, Exploit Addon Public and Glazed), plus Minescript and DonutAH, are hidden by default; remove an id to stop hiding it. Matching ignores case, treats `-`, `_` and spaces as equivalent, also matches the loaded mod display name when the id differs from it, and drops events whose Log4j logger name matches the id. Hidden mods override the whitelist and are not removed from Mod Menu. In `latest.log` and exports they are removed from Fabric's mod list and `Reloading ResourceManager` line (with the mod count adjusted) and their own log events are dropped. Configs from 1.0.9 or older get the default list merged once on load; after that, deselect a mod to unhide it. |
| `whitelist` | default above | Java regexes tested per line. A matching line is kept from drop patterns; redaction still applies to it, except `hideSelf` self-lines and `hiddenMods` lines, which always drop when enabled. |
| `literal` | list above | Plain substrings. Anywhere a string appears on a line, that line (or whole log event) is removed. Regex characters such as `+` or `.` are treated literally. |
| `regex` | list above | Java regular expressions, tested against each log line with `find()`. The defaults drop generic hidden-mod leftovers that have no mod name in the text (Meteor font list/failures, UI Utils version check, Meteorist registrations, PantsMod startup lines, SeedCracker saving lines) and DonutAH's bare scalar debug values, so offline export/shutdown cleanup matches the live filter. Invalid expressions are skipped with a warning. |

### How to add a pattern

- To hide a word or mod name, add it to `literal`: `"my-mod-id"`.
- To hide a pattern, add it to `regex`: `"my-mod[-_]?(client|addon)"`.
- To preserve a diagnostic line from being dropped, add a regex to `whitelist`, for example `^\\s*- [a-z0-9_.-]+ \\d` for Fabric mod-list entries or `Mixin apply.*failed` for mixin errors. Whitelisted lines are kept in the log, but enabled redaction categories still redact private text on them.
- To hide a specific mod from logs, use the **Mods (N)** screen or add its id to `hiddenMods`. OpSec, ExploitPreventer, UI Utils and common cheat clients are already in the default list.
- To show LogScrubber again in logs and Mod Menu, set `"hideSelf": false` and restart.

### Matching rules

- Drop matching is **per log event** for stack traces and other multi-line events: if any non-whitelisted line matches, the whole event is removed. The exceptions are Fabric Loader's `Loading N mods` block and `Reloading ResourceManager` resource lists, which are scrubbed line-by-line/token-by-token so hidden mods look absent instead of leaving gaps; there the mod count is recalculated from the remaining unique entries.
- Redaction runs on every kept line, including stack-trace lines and thread names. Line endings (CRLF or LF) are preserved.
- With `regex` and `whitelist`, `^` and `$` match the start and end of each line.
- A missing config is created automatically. Invalid JSON or a config with no usable drop patterns and no redaction enabled disables filtering and cleanup for that session without overwriting the file.
- Invalid regex entries (including invalid whitelist regexes), unknown field names and an unknown `profile` are logged as `Config warning: ...` and skipped, so one typo does not disable the rest. These warnings do not mention `logscrubber` and stay visible in the log even with `hideSelf: true`.
- Config is read at startup; restart after editing it (the language button in the UI applies immediately to LogScrubber screens).

## How Minecraft logs work

Minecraft 1.21.11 uses Log4j2 with a `File` appender (`RollingRandomAccessFile`) writing `logs/latest.log` with this layout:

`[%d{HH:mm:ss}] [%t/%level]: %msg{nolookups}%n`

What this means in practice:

- File lines look like `[12:03:47] [Render thread/INFO]: message`.
- Levels are `TRACE`, `DEBUG`, `INFO`, `WARN`, `ERROR` and `FATAL` (root level is `INFO`).
- Exceptions are multi-line events: the header is followed by lines such as `java.lang.RuntimeException: ...`, `\tat ...`, `Caused by: ...` and `... N more`. LogScrubber handles those as one event and preserves stack traces when rewriting.
- On the next startup, the previous `latest.log` is rolled into a gzip file named `logs/YYYY-MM-DD-N.log.gz`.
- LogScrubber scrubs both the `File` appender and the console `SysOut` appender (the output PrismLauncher shows in its log window); `ServerGuiConsole` and the Tracy listener are left untouched.
- Fabric Loader writes its banner, mod list and some dependency warnings **before** mod entrypoints such as `preLaunch` run. When LogScrubber attaches at `preLaunch`, it rewrites the current `latest.log` in place to remove/redact those startup lines immediately, then filters every later event live. The normal shutdown cleanup is a second pass for safety and for other logs.
- Line endings can be CRLF or LF depending on the writer; LogScrubber preserves the original endings of every line it keeps.
- By default LogScrubber never modifies `hs_err_pid*.log` or `debug.log`. `crash-reports/*.txt` are only modified when `scrubCrashReports` is enabled.

### If Minecraft crashes

- In 1.21.11 an uncaught client crash logs the exception through Log4j (the live filter still applies to matching events), writes a report to `crash-reports/crash-YYYY-MM-DD_HH.MM.SS-client.txt`, prints the report to standard output/launcher console and exits with code `-1`. There is no in-game crash screen in this version.
- Fabric API's `fabric-crash-report-info-v1` adds a `Fabric Mods` section to crash reports, and some clients (for example Meteor Client) add their own sections listing active modules.
- With `scrubCrashReports: true`, LogScrubber mixes into `CrashReport.saveToFile` and rewrites the saved `.txt` immediately with the same drop/redaction rules. It also scrubs existing `crash-reports/*.txt` at startup and on normal shutdown. The crash-report copy printed by the game outside Log4j logging is not intercepted.
- The shutdown cleanup runs from `Minecraft.close()`, which is not called on a crash or forced kill. With `liveFilter: true` (default), the startup lines were already cleaned at `preLaunch` and every later line is cleaned before it is written, so `latest.log` is already clean on disk if the game crashes or is closed with ALT+F4.
- `hs_err_pid*.log`, `debug.log`, launcher logs and server logs are never modified.

### Log files at a glance

| Path | What it is | LogScrubber behavior |
|---|---|---|
| `logs/latest.log` | Current session, plain text, Log4j pattern above. Rolled at next startup. | Startup lines rewritten clean when attaching; filtered/redacted live before each write when `liveFilter` is on; scrubbed again on normal shutdown. |
| `logs/latest-clean.log` | Copy created by **Export clean log**. | Written by the export button; `latest.log` is not modified. |
| `logs/YYYY-MM-DD-N.log.gz` | Previous session rolled by Log4j and compressed with gzip. | Kept in `logs/` with Minecraft's normal name; scrubbed in place on normal shutdown (only rewritten if something changed). |
| `logs/*.log` | Other plain log files in `logs/`. | Scrubbed on normal shutdown, except `debug.log` and `hs_err_pid*.log`. |
| `logs/*.log.gz` | Other gzip log files in `logs/`. | Scrubbed on normal shutdown, except `debug.log.gz`. Corrupt archives are left untouched. |
| `logs/debug.log`, `logs/hs_err_pid*.log` | Diagnostic logs some setups create; `hs_err_pid*` is the JVM fatal error log. | Never modified. |
| `crash-reports/*.txt` | Crash reports. | Scrubbed immediately when saved, at startup and on shutdown only if `scrubCrashReports` is `true`; otherwise never modified. |
| Launcher logs, telemetry | Outside the instance's `logs/`. | Never modified. |

## Limits

- Startup lines written before `preLaunch` are cleaned by an in-place rewrite at attach time; if the file is larger than 32 MB or the appender is unsupported, the rewrite is skipped and shutdown cleanup handles them later. Normally `latest.log` is already clean while playing.
- The real-time scrub covers `latest.log` and the Log4j console `SysOut` appender (PrismLauncher's console window). Fabric Loader logs its banner, mod list and dependency warnings before mod entrypoints such as `preLaunch` run: `latest.log` is rewritten in place at attach time, but console lines already printed before `preLaunch` cannot be retracted; console events after `preLaunch` are filtered live. Other appenders (`ServerGuiConsole`, Tracy), launcher logs and raw JVM/native output printed outside Log4j are not filtered.
- `hideSelf` hides the Mod Menu entry, mod count and log lines. It does not delete the jar or hide LogScrubber from mod-specific lists other than Mod Menu (vanilla Minecraft has no in-game mods list).
- `redactNetwork` keeps stack-trace/class diagnostics intact and only redacts version-like numbers when they appear in a network context; unusual custom address formats may not match.
- `whitelist` only prevents lines from being dropped; redaction still runs on whitelisted lines. Explicitly hidden mods (`hiddenMods`) and `hideSelf` still override it and drop matching lines.
- `hiddenMods` matches lines by mod id, loaded display name and Log4j logger name; a mod that logs only generic messages with neither its id/name in the logger/message may still show those lines.
- Crash-report console copies printed outside Log4j, launcher logs, telemetry and raw JVM crash output (such as `hs_err_pid*.log`) are not redacted.
- Jars, config files and other client-side files are not hidden by this mod.
- No administrator rights or extra permissions are needed. LogScrubber only writes inside the Minecraft instance folder (mainly `logs/`, `crash-reports/` and `config/`) using the same normal file access Minecraft already has.

## Build

Requirements: JDK 21 and network access for the Gradle wrapper and Fabric Loom dependencies.

```bash
./gradlew test build
```

The mod jar is written to `build/libs/logscrubber-1.0.10.jar`. Tests use JUnit 5 (59 tests) and cover config parsing and migration, unknown-field preservation, profiles, whitelist, hidden mods, literal/regex matching, default rules for hidden-mod leftovers and DonutAH debug noise, self-hiding, Fabric mod-list and ResourceManager partial scrubbing, path/identity/network/hardware redaction, record grouping, live rewrite policy formatting, file and console filtering/redaction through real Log4j appenders, export, streaming file/gzip/crash-report cleanup (including idempotency and excluded files), in-place startup scrub through a real Log4j appender, and translation bundle completeness.

Build stack: Fabric Loom `1.17.21` (remap) + Gradle `9.9.4`, Minecraft `1.21.11`, official Mojang mappings, Fabric Loader `0.20.1`.

## Project layout

```
src/main/java/dev/logscrubber/
  LogScrubberMod.java          preLaunch entrypoint, active config/scrubber/stats and crash hook
  config/                      flat JSON config, profiles and loader
  i18n/                        Lang loader and translation lookup
  match/                       compiled literal/regex and whitelist pattern sets
  clean/                       Scrubber (drop + redaction + preview), stats, log/gzip/crash cleaner and export
  log4j/                       File appender hook, drop filter and ScrubbingRewritePolicy
src/client/java/...            client entrypoint, Mod Menu settings/preview/info/hidden-mods screens, UI helper, crash-report mixin and optional Mod Menu mixin/plugin
src/main/resources/            fabric.mod.json, mod icon shown in Mod Menu and assets/logscrubber/lang/*.json translations
assets/                        logo.svg, logo.png, icon.svg, icon.png
```

## Support

If LogScrubber is useful to you, you can support development on Ko-fi: https://ko-fi.com/trizzoth

## License

MIT
