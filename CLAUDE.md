# CLAUDE.md

Guidance for Claude Code working in this repository.

## What this is

An Android remote control for the didban travel node (the Raspberry Pi called the travel node). The server is [1995parham-me/didban](https://github.com/1995parham-me/didban); its JSON comes from `internal/travel/travel.go` (`State`, `Client`), `internal/infra/nmcli/nmcli.go` (`Device`, `Network`, `Seen`), `internal/tunnel/tunnel.go` (`Snapshot`, `Exit`) and the handlers in `internal/cmd/serve/travel.go` and `web.go`. When the server changes a struct, change `core/api/.../Models.kt` and its sample JSON in `core/api/src/test/resources/` together.

The build setup is copied from passwords-droid; the `android:android-projects` skill has the toolchain rules (JDK 17 only, AGP 9 built-in Kotlin, never apply `org.jetbrains.kotlin.android`, warnings as errors, Compose versions from the BOM).

## Commands -- always `just`

```bash
just doctor    # confirm the toolchain is usable
just ci        # ktlint, android lint, tests, debug build
just test      # unit tests (JVM + Robolectric)
just fmt       # ktlint format
just install   # debug build onto the connected device
```

## Modules

```text
core/api/   kotlin("jvm")  models, DidbanClient, Discovery, Subnets, Priorities, SelfTestOutput, Summary and Alerts -- NO Android
app/        application    Compose UI, Settings (DataStore) and TokenCipher (Keystore), NodeRepository, MonitorService
```

Keep Android out of `core/api`. Anything that decides what a JSON field means, which hosts to probe, or what a notification says belongs there and is tested there.

## Rules that matter

- **Every field has a default.** Go writes a nil slice as `null` (`coerceInputValues` turns it into the default) and leaves `omitempty` fields out; a newer server may add fields (`ignoreUnknownKeys`).
- **Cleartext only to private IPv4 literals.** `DidbanClient` checks `Ipv4.isPrivate` before it opens a socket. The network security config cannot name the hotspot's random subnet, so this check is the real limit. Never add a client that resolves names or skips it.
- **The token never reaches a log, an exception message or a URL.** It is sealed by `TokenCipher` (AES-GCM, Android Keystore) and opened only to build the `Authorization` header.
- **403 has two causes**: a wrong token, or a hotspot the node does not trust. Say both wherever a 403 is shown (`ui/Errors.kt`).
- **The monitor is a `connectedDevice` foreground service**, with `CHANGE_NETWORK_STATE` as its companion permission. `dataSync` has a daily limit on Android 15 and later; do not switch to it.
- **Android 17 needs `ACCESS_LOCAL_NETWORK`** for an app that targets 37. `MainActivity` asks for it at start.

## Tests

The JVM tests in `core/api` parse realistic JSON built from the Go structs, run the client against a local `HttpServer`, and check discovery, the subnet sweep, priorities and the self-test colours. `app` has Robolectric tests on SDK 34 (`robolectric.properties`) for the notifications.

## Secrets

This repository is private, but no token, password or real network name goes into it. Test data uses example addresses and invented names.
