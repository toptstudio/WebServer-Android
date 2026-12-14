# Host HTML authenticated storage API support

## Confirmed cause

`ServerHandler.handleRequest()` routed every request to `serveStaticSite()` whenever Host HTML was enabled. That helper is correctly designed for ordinary static website paths and accepts only GET/HEAD, so storage API POST requests from hosted web tools received `405 Method Not Allowed` before the file-manager upload/action handlers could run.

## New behavior

- Ordinary website paths continue to serve static content in Host HTML mode.
- Recognized file-manager API reads (`?json=1`, `?info=1`, `?archive=1`) are routed to the existing file-manager API handlers.
- Existing storage write requests are routed to their existing handlers when a username and password are configured in Secure Mode and the Basic Authorization header is valid.
- The supported write request formats match the built-in file manager: `application/x-www-form-urlencoded`, `application/octet-stream`, and `multipart/form-data`.
- Upload finalize and chunk-continuation requests are recognized through their `action`/`token` query parameters even when the request uses `text/plain` or an empty body.
- When Secure Mode credentials are not configured, Host HTML storage API requests return `403 Forbidden` with guidance to configure a password.
- When credentials are configured but invalid/missing, the API returns `401 Unauthorized` and a real Basic-auth challenge.
- Custom-domain virtual-host requests remain isolated static-site roots; their mutations are not redirected into the global storage folder.
- Public direct file and ZIP links remain intentionally public and are now reachable before global Host HTML static-site routing. This preserves the owner's intended sharing behavior.

## Scope

This enables the app's existing storage API (file/folder creation, upload, rename, delete, archive editing/extraction and metadata reads) for authenticated hosted-site tools. It does not add PHP/CGI execution or an arbitrary application backend; hosted pages must call the supported storage API using the documented existing form/multipart/octet-stream request formats.

## Regression checks

Run:

```sh
python3 tests/check_auth_regressions.py
python3 tests/check_stability_regressions.py
python3 tests/check_host_html_write_access.py
```

The Host HTML regression checks cover the API routing classifier, Secure Mode gate, direct-download ordering, static GET/HEAD behavior and custom-domain isolation.
