# Go Online public URL diagnosis and fixes

## Source-level causes identified

1. The previous SSH manager treated an authenticated SSH session plus accepted reverse forwarding as a successful tunnel before receiving the public URL. URL discovery then ran asynchronously. If the provider banner or JSON event was not parsed, the manager stayed connected with an empty URL and did not try the next provider.
2. The old banner/JSON readers stopped as soon as `Channel.isConnected()` became false. A relay may close its output channel immediately after writing the assigned address, leaving buffered output unread.
3. The previous Pinggy candidate used `a.pinggy.io`, username `free`, and fixed remote port `80`. The current Pinggy quickstart documents `free.pinggy.io` on SSH port `443` with dynamic remote port `0`; Pinggy also documents `qr`/`aqr` as valid username keywords.
4. The reverse-forward destination was `localhost`, while this app binds its tunnel-only HTTP server to `127.0.0.1`. On systems where `localhost` resolves to IPv6 `::1`, this can point the relay at the wrong address.
5. The tunnel-only loopback listener inherited the app's HTTPS preference. The free HTTP tunnel providers terminate public HTTPS at their relay and forward plain HTTP through SSH to the local service; a TLS-only loopback listener would reject that traffic.
6. The Go Online activity read saved state before registering broadcast receivers, creating a small window where the URL-ready or stopped event could be missed.

## Changes made

- A provider is now successful only after both remote forwarding and public URL discovery complete.
- If a provider accepts SSH but does not announce a recognized URL, the manager disconnects and tries the next provider.
- Pinggy now uses `free.pinggy.io:443`, `qr@` and dynamic remote port `0`.
- localhost.run remains the structured JSON fallback on port 22; Serveo remains a final fallback on port 443.
- Reverse forwarding targets `127.0.0.1` explicitly.
- The tunnel-only server always speaks HTTP locally. The LAN-facing server still respects the user's HTTPS setting.
- JSON and banner readers drain already-buffered bytes before checking whether the channel closed.
- URL parsing recognizes current and legacy Pinggy and localhost.run hostnames, and prefers HTTPS when both URL variants arrive together.
- The Go Online activity registers event receivers before reading persisted state.
- A persisted `ssh_tunnel_connecting` state now keeps the screen accurate across reopening the activity. The screen says CONNECTING until a public URL is received; it only says RUNNING after the URL is ready.
- The Settings screen keeps only the outlined ON/OFF status badge for Host HTML, HTTPS and High Speed Mode; the extra native Switch widgets were removed. The row itself toggles the saved preference.

## Validation and remaining limits

- Android resource compilation, Java compilation, R8/D8, APK packaging and APK signing were completed successfully.
- URL extraction was exercised against Pinggy (`*.a.pinggy.link`, `*.run.pinggy-free.link`), localhost.run (`*.lhr.life`, `*.localhost.run`) and Serveo (`*.serveo.net`) examples; HTTPS is preferred when both schemes are present, and reserved `admin` addresses are filtered.
- The APK signer certificate matches the previous Settings Organized APK.
- This build environment could not resolve external provider hostnames for a live SSH connection, and there is no Android device/emulator here. The actual relay handshake, provider availability, carrier/firewall policy and public browser response still require testing from the phone's network.

## Official provider documentation consulted

- Pinggy Quickstart: https://pinggy.io/docs/
- Pinggy HTTP/HTTPS tunnels: https://pinggy.io/docs/http_tunnels/
- Pinggy SSH usage: https://pinggy.io/docs/usages/
- Pinggy QR keyword: https://pinggy.io/docs/advanced/qr_code/
- localhost.run CLI: https://localhost.run/docs/cli
