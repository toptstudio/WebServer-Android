# Source maintenance notes

This file keeps implementation rationale out of HTML, CSS, JavaScript, and Java source comments. Keep source comments for licenses, public API documentation, compiler or linter directives, and security-analysis annotations that must remain next to code.

## Cloudflare relay transport

The Android origin listener is bound to `127.0.0.1` and uses plain HTTP. `CloudflareConnector` opens a normal HTTP socket to that private loopback listener; it does not perform a TLS handshake with the local origin. Public HTTPS is handled at the Cloudflare Worker edge, then the authenticated connector forwards the request to Android. Do not enable TLS on the private loopback listener unless the connector is changed to speak TLS as well.

## Hosting settings and storage access

- **Host HTML** controls directory presentation: when enabled, a directory containing `index.html` is served as a hosted page instead of showing the generated file list. It is not an Android storage permission and does not broaden the selected storage root.
- **Secure Mode** gates file-changing operations. The request handler rejects mutation requests unless Secure Mode credentials are configured and the request is authenticated. Keep this gate even when hosting is public.
- A public Worker does not grant Android permissions, but it does make the server's existing HTTP routes reachable from the internet. Files already exposed by the selected storage root may therefore be readable through those routes. Do not treat the Cloudflare connector or loopback binding as a public-access control.
- The central POST authorization check must remain before request-body parsing, upload routing, finalization, and other file mutations. Upload/finalize handlers rely on that earlier gate.
- A browser session is revoked using the client address associated with its session cookie.

## Cloudflare API TLS

The Cloudflare API client uses `HttpsURLConnection` and the platform certificate-chain and hostname verification. Static public-key pinning is not configured because the app does not control Cloudflare's certificate rotation. The CodeQL certificate-pinning annotation remains in source.

## WebSocket handshake digest

The connector uses SHA-1 only to calculate the `Sec-WebSocket-Accept` value required by RFC 6455 during the WebSocket handshake. It is not used as a general-purpose cryptographic digest. The CodeQL weak-cryptography annotation remains next to the call.

## Cleanup record

The following explanatory source comments were moved here and removed from code:

- `ServerService.java`: private loopback HTTP and public HTTPS termination rationale.
- `CloudflareApiClient.java`: platform TLS verification and external certificate-pinning rationale.
- `CloudflareConnector.java`: the RFC 6455 WebSocket handshake digest explanation.
- `ServerHandler.java`: session revocation scope and the ordering of the central write-authorization gate.

CodeQL directives were preserved. No runtime logic, storage permissions, settings, user-facing text, HTML markup, CSS rules, or JavaScript behavior was changed. The reviewed HTML, CSS, and JavaScript files contained no other removable explanatory comments.
