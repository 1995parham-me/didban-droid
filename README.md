# didban-droid

An Android remote control for the travel node: the Raspberry Pi that runs [didban](https://github.com/1995parham-me/didban) in travel mode. The node joins a phone hotspot or a saved Wi-Fi as its uplink and carries its own LAN through a tunnel. The app shows the tunnel and the uplink, manages the node's saved Wi-Fi networks, opens the portal window for a hotel or café login page, runs the node's self-test, and can watch the node from a notification.

## What it does

- **Status**: the tunnel (up or down, the exit, its protocol and delay), the uplink (SSID, signal, address), the devices on the LAN, the node's temperature and the portal window with a countdown. Pull down to refresh; the screen also refreshes every 5 seconds while it is open.
- **Networks**: the saved networks, highest priority first. Connect to one, move it up or down, mark it as a trusted hotspot, or forget it after a confirmation. A scan lists the networks in range, and "add" saves one with its password and priority.
- **Actions**: open the portal window for 1 to 15 minutes, or end it. Run the self-test, normal or fail-closed. The fail-closed test stops the tunnel for a few seconds, and the app asks first. PASS lines are green, FAIL lines are red, INFO lines are neutral.
- **Settings**: the token, a manual address, and the monitor.
- **Monitor**: a foreground service polls the node every 30 seconds. Its notification reads like `chopper · tunnel up · hy2-home 265 ms · 3 devices`. A second notification alerts when the tunnel goes down, the portal window opens, or the node stops answering.

## How the app finds the node

The app speaks to didban's API on port 9465 with the token in an `Authorization: Bearer` header. It looks for the node in this order and keeps the last address that worked:

1. The last address that worked.
2. The manual address from Settings, if one is set.
3. `10.81.0.1`, the node on its own LAN Wi-Fi.
4. `10.82.0.1`, the node on its setup Wi-Fi.
5. Every other host on the phone's hotspot subnet, in parallel, with short timeouts. The first one that answers `GET /api/travel` with a `mode` is the node.

When the phone's hotspot is the node's uplink, the phone is the node's gateway. didban lets the gateway in only when the hotspot is marked as trusted on the node and the token is right; anything else gets `403`. The app shows a `403` in red and says which of the two to check. To mark the hotspot as trusted, join the node's LAN Wi-Fi once and tick "Trusted hotspot" on the Networks screen.

## Pairing

The token is the node's `TRAVEL_DIDBAN_TOKEN`, and Parham keeps it in his password store. Copy it from there, open Settings, paste it into the token field and tap Save. The app seals the token with an AES key in the Android Keystore before it writes it to disk, and it never logs the token. Android backup does not include the app's data.

## Cleartext HTTP

didban speaks plain HTTP on private addresses. Android picks the hotspot's subnet at random, and a network security config can name single hosts but not a range. So `network_security_config.xml` allows cleartext, and the app limits it in code: its only network client refuses any host that is not an IPv4 literal in `10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16` or `127.0.0.0/8`, before it opens a socket. The app resolves no names.

## Permissions

| Permission | Why |
| --- | --- |
| `INTERNET` | Any network request. |
| `ACCESS_LOCAL_NETWORK` | Android 17 blocks the LAN and the hotspot for an app that targets it until this is granted. The app asks at start. |
| `POST_NOTIFICATIONS` | The monitor's notification and alerts. The app asks when you turn the monitor on. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `CHANGE_NETWORK_STATE` | The monitor runs as a `connectedDevice` foreground service, which Android 14 and later allow only with one of a short list of permissions; `CHANGE_NETWORK_STATE` is the one granted at install. |

## Building

The toolchain is the same as in passwords-droid and sms-droid: JDK 17, AGP 9 with built-in Kotlin, Compose and Material 3 from the Compose BOM, compileSdk 37.2, minSdk 34. The commands are in the `justfile`:

```bash
just doctor
just ci
just install
```

`just doctor` checks the JDK and the Android SDK. `just ci` runs what CI runs: ktlint, Android lint, the tests and the debug build. `just install` builds the debug APK and installs it on the phone that `adb devices` lists. The debug build has the application ID `me.parham1995.didban.debug`, so it installs beside a release build.

CI on GitHub Actions runs four jobs on each push: format and lint, tests, the debug APK (kept as an artifact), and a release build with R8 that `tools/verify-apk.sh` checks.

## Layout

```text
core/api/   kotlin("jvm")  the API's JSON, the HTTP client, discovery, subnets, priorities, the self-test colours, the notification text -- no Android
app/        application    Compose UI, the Keystore and settings, the monitor service and its notifications
```
