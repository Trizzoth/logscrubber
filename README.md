<p align="center"><img src="assets/logo.png" alt="LogScrubber logo" width="320"></p>

# LogScrubber

Client-side Fabric mod for Minecraft 1.21.11 (Java 21). It removes configured strings from `logs/latest.log` in real time and scrubs old logs on normal shutdown.

## What it does

- Hooks the vanilla `File` Log4j appender at `preLaunch` and denies events that match any configured pattern. The console is not filtered.
- On normal client shutdown, scrubs `logs/latest.log`, `logs/*.log.gz` and `logs/*.log`. Files are only rewritten when something is removed.
- Never touches `hs_err_pid*.log`, `debug.log`, `crash-reports` or the launcher log.
- Config lives in `config/logscrubber.json` and is created with defaults on first launch.

## Config

```json
{
  "enabled": true,
  "caseInsensitive": true,
  "regex": false,
  "sources": [
    { "name": "example", "patterns": ["meteor-client", "Meteor"] },
    { "name": "regex-example", "regex": true, "patterns": ["wurst[0-9]+"] }
  ]
}
```

Top-level `caseInsensitive` and `regex` are defaults. Each source can override `enabled`, `caseInsensitive` and `regex`. With `regex: false` patterns are literal substrings. Malformed config disables the mod for that session without overwriting the file. Changes require a restart.

## Build

```bash
./gradlew test build
```

The jar is written to `build/libs/`.

## Limits

- Lines that Fabric logs before `preLaunch` (startup banner and mod list) cannot be blocked live; they are removed on the next normal shutdown.
- A crash or forced kill skips the cleanup.
- The mod's jar, config folder and other client files are not hidden.

## License

MIT
