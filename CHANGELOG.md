## Unreleased

- **Home** only selects a country; the app tests that country’s nodes and picks the fastest. Specific nodes are chosen on the Profiles tab.
- Country filter lists stay **alphabetical** (selected/connected country is never pinned to the top).
- **DNS modes:** Plain, DNS-over-HTTPS (DoH) and DNS-over-TLS (DoT), configurable in Settings.
- **Diagnose** screen (Settings → Diagnose): one-tap network, DNS, server, TLS, proxy, exit IP and leak-signal report with share.
- **AppViewModel** split: smart connect, country detection and post-update helpers under `ui/vm/`.
- Unit tests restored/extended (`ProfileFilter`, `Countries`, DNS config) and run in CI before the APK build.

## 1.1.0

- Per-architecture APKs (arm64-v8a, armeabi-v7a, x86, x86_64) plus a universal one; arm64 is about a quarter of the old size.
- Release builds are minified and resource-shrunk; every build is signed with the same key so updates install over each other.
- Certificate pinning (with a "Fetch from server" button) replaces the removed "allow insecure" option.

# Changelog

## 1.0.1 — connection pipeline and latency testing

### Connection pipeline

- **Correct startup order:** the service now builds/validates the Xray config, creates the TUN
  (`ParcelFileDescriptor`), starts hev-socks5-tunnel with the raw TUN fd and the allocated loopback
  SOCKS port, then starts Xray. The UI is set to `CONNECTED` only after the SOCKS listener answers.
- **Correct shutdown order:** stop Xray first, then tun2socks, then close the TUN fd. The PFD is never
  detached.
- **Hard readiness check:** poll `127.0.0.1:<socks_port>` with a TCP connect every 200 ms for 3 s.
  Failure returns a visible `Core failed to start: …` state instead of a false `CONNECTED`.
- **Config validation:** `XrayConfigValidator` checks the generated JSON structure (one loopback SOCKS
  inbound, expected port, supported proxy outbound, direct/blackhole outbounds, unique tags, DNS
  servers). Immediately before starting, libXray's real `testXray` constructor validates the config.
- **Socket protect:** libXray's dialer/listener controller is registered before Xray starts, and every
  `protect(fd)` result is logged. The app is also excluded from the VPN, so core sockets cannot loop.
- **Diagnostics:** `adb logcat -s AetherPipeline` shows the raw TUN fd, MTU, IPv4/IPv6, local SOCKS
  port, protocol/core type, tun2socks start, Xray config test/start, SOCKS readiness, protect results
  and shutdown order.
- **Bounded core test:** config construction is validated before installing a bad tunnel; a failed
  bridge or core tears down in reverse order and publishes an error.

### Latency testing UI

- **TCP test:** direct 3 s `Socket.connect()` to each profile's host/port.
- **HTTP test:** protocol-level HTTP HEAD via libXray `pingBatch` to
  `https://www.gstatic.com/generate_204`, giving a real end-to-end RTT through VLESS/Trojan/SS/Hysteria2.
- **Bulk testing:** per-subscription test button plus test-all, with TCP concurrency capped at 8;
  libXray HTTP batches are capped at 5 and run sequentially.
- **In-place results:** TCP and HTTP values update as they arrive and are persisted in MMKV.
- **Color thresholds:** green `<200 ms`, yellow `200–800 ms`, red `>800 ms` or timeout. Untested
  profiles show a neutral dash.
- **Sorting:** after a bulk test the subscription is reordered by HTTP latency, then TCP latency.
- **Cancellation:** leaving Profiles cancels all test coroutines; starting another subscription test
  cancels the previous one.
- **No tunnel test traffic:** the UI app's UID is excluded from the VPN in every routing mode, so test
  sockets go direct; the HTTP tester uses a temporary Xray instance in the UI process, separate from
  the `:vpn` core.

## 1.0.0 — initial import

Initial Android client with Compose UI, subscription parser, MMKV persistence, per-app routing,
hev-socks5-tunnel, libXray and VLESS/Trojan/Shadowsocks/Hysteria2 support.
