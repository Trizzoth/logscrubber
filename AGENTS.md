# AGENTS.md — LogScrubber

Standalone **client-side Fabric mod** for Minecraft 1.21.11 / Java 21 (mod id `logscrubber`, repo `Trizzoth/logscrubber`). It is **not** a Meteor addon. No Fabric API at runtime; Mod Menu is optional (`modCompileOnly`).

## Build and test

`java` is not on PATH here. Use a JDK 21 (PrismLauncher's `java-runtime-delta` works):

```bash
export JAVA_HOME="$HOME/AppData/Roaming/PrismLauncher/java/java-runtime-delta"
./gradlew test build --no-daemon --console=plain
```

- Single test: `./gradlew test --no-daemon --tests 'dev.logscrubber.clean.ScrubberTest'`
- Output: `build/libs/logscrubber-<mod_version>.jar`. JUnit 5 tests (currently 59).
- CI (`.github/workflows/build.yml`) runs `./gradlew build --no-daemon` on push/PR and uploads the jar.

## Architecture

- `src/main` = preLaunch/common (config, matching, Scrubber, LogCleaner, Log4j hook); `src/client` = client entrypoint, screens, mixins (Loom `splitEnvironmentSourceSets`). `fabric.mod.json` version is expanded from `gradle.properties` `mod_version`.
- `LogScrubberMod` (`preLaunch`): loads config **once** (all config edits need a restart), compiles `Scrubber`, installs `AppenderHook`, exposes shutdown/crash hooks.
- `AppenderHook`: wraps the vanilla Log4j `RollingRandomAccessFile` file appender and the `SysOut` console appender (PrismLauncher console), leaving `ServerGuiConsole`, `Tracy`, launcher logs and raw JVM output untouched. It always attaches one `RewriteAppender` + `ScrubbingRewritePolicy` targeting both appenders plus a `FileAppenderFilter`; the policy handles redaction and the partial rewrites of Fabric's mod list and `Reloading ResourceManager` lines, while the filter drops whole matching events. Console lines printed before `preLaunch` cannot be retracted; `latest.log` startup lines are rewritten in place through the file appender manager's reflected `RandomAccessFile` (skips files >32 MB). Re-attaches on Log4j reconfiguration.
- `Scrubber` is the single rules engine for live events, shutdown cleanup, export, preview and crash reports. Drop matching is **per log event** for stack traces and other multi-line events; Fabric's `Loading N mods` block and `Reloading ResourceManager` list are scrubbed entry/token-level (hidden entries and nested children removed, unique mod count recalculated) so the log looks like the hidden mods were never installed.
- `hiddenMods` resolves each id plus its Fabric Loader display name at load; the live filter also checks the Log4j logger name. `hideSelf` removes the Mod Menu entry via `ModMenuMixin`, which `LogScrubberMixinPlugin` applies only when Mod Menu is loaded (reflection + `remap = false`).
- Shutdown: `MinecraftCloseMixin` -> `LogScrubberMod.onClientStopping` -> `LogCleaner.cleanupOnShutdown`. Crash reports: `CrashReportMixin` -> `scrubCrashReport`, only when `scrubCrashReports` is on (also scrubbed at startup).
- UI text lives in `src/main/resources/assets/logscrubber/lang/{en_us,es_es,pt_br}.json` and is read through `dev.logscrubber.i18n.Lang`. Every new UI string needs all three files; `LangTest` enforces equal keys and placeholders. The language button in each screen's top-right corner cycles and saves `language`.

## Hard invariants

- **Never delete or rename logs** (including rolled `logs/YYYY-MM-DD-N.log.gz`); clean in place. Write only inside the Minecraft instance folder (`logs/`, `crash-reports/`, `config/`). Never modify `debug.log` or `hs_err_pid*.log`.
- Malformed or non-object JSON config must never be overwritten; disable filtering for that session with `Config warning: ...` lines that do not contain `logscrubber` (so they survive `hideSelf`).
- Profiles only reset/apply toggle booleans; they never erase `literal`, `regex`, `whitelist` or `hiddenMods`. Legacy `support` maps to `privacy`. `ghost` is the cheat-client profile: only `liveFilter`, `stats`, `scrubCrashReports`, `hideSelf` ON, all redactions OFF.
- Four redaction categories default OFF; `hideSelf` defaults OFF. `caseInsensitive` affects only `literal`, `regex`, `whitelist`; `hideSelf` and `hiddenMods` are always case-insensitive and override the whitelist.
- `hiddenMods` defaults to `opsec`, `exploitpreventer`, `ui_utils`, the known cheat clients (meteor-client, meteorplus, meteor-rejects, meteorist, baritone, wurst, liquidbounce, bleachhack, thunderhack, asteroid, autism, boxclient, fireclient, optixclient), common cheat addons (streak-addon, exploit-addon-public, glazed) plus Minescript and DonutAH. Profiles never clear `hiddenMods`. `configVersion` is 4: older configs get the current default hidden mods, v3 literal additions (nether-pathfinder, PantsMod, Reflections took, seedcrackerx-api), v4 literal additions (generic hidden-mod leftovers such as Failed to load system font, Registering ..., saving seeds...) and default regexes (UI Utils version check, font families, bare Loading/Loaded in/Saving, DonutAH bare scalar lines) merged once on load; `ConfigLoader.save` preserves unknown top-level JSON fields.
- UI screens save immediately, but runtime behavior only changes after restart. Use the custom widgets (`LogScrubberButton`, `LogScrubberModButton`, `LogScrubberUi`) instead of vanilla gray buttons. In-game mod icon is `src/main/resources/assets/logscrubber/icon.png`; root `assets/` holds logo/icon sources.

## Verification and release

- In-game test harnesses live outside this repo (temp dir + PrismLauncher `LogScrubber Test` / Wurst instances). Do not touch the user's normal instances. They check screens, live filtering after forced kill, gzip rollover, crash reports and `hideSelf`.
- Release flow: bump `mod_version` in `gradle.properties` and the jar name in `README.md`, commit/push, wait for CI green, tag `vX.Y.Z` and attach `logscrubber-X.Y.Z.jar` with its SHA-256.
- Repo is public: no user paths, IPs, tokens or personal log content in committed files. Use placeholders.
