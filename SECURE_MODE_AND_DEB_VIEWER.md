# Secure Mode browser sessions and Debian package viewer

## Secure Mode behavior

- GET/HEAD browsing, metadata, previews, archive listings and direct reads remain available while Secure Mode is configured and locked.
- Only write/mutation requests require a valid browser unlock session. This includes uploads, create, edit/save, rename, delete, archive extraction, and archive-entry changes.
- The website uses its own in-page Unlock modal; the server deliberately does not send a `WWW-Authenticate` header, so browsers do not display the native Basic-auth popup.
- Successful unlock creates an HttpOnly `WS_AUTH` cookie with `Max-Age=3600` and `SameSite=Strict`. The server keeps the corresponding token for one hour. Lock now revokes that token and clears the cookie.
- Changing Secure Mode credentials revokes existing browser sessions.
- The session is held in the running server process. Restarting the Android app/server invalidates in-memory sessions and requires unlocking again.

## Debian `.deb` viewer

- `.deb` files are recognized as Debian `ar` packages and open in the same archive-list UI used by ZIP/JAR/APK.
- The viewer lists outer package members and expands `control.tar` / `data.tar` and gzip-compressed `control.tar.gz` / `data.tar.gz` into browsable inner paths.
- Package entries can be previewed or downloaded. The `.deb` viewer is read-only in this implementation; it does not rewrite package contents.
- Entry paths are normalized to prevent traversal, and package member, entry-count, and expanded-cache size limits are enforced.
- Compression limitation: this build does not include XZ, Zstandard, or BZip2 decoders. For `control.tar.xz`, `data.tar.xz`, `.zst`, or `.bz2` members, the compressed outer member remains visible and downloadable, but the inner file tree cannot be expanded. Plain TAR and GZIP TAR members are browseable.

## Protected upload/data integrity components

The following files are intentionally unchanged from the Screenshots9 editor-fix baseline:

- `UploadHandler.java`
- `ChunkedUploadManager.java`
- `IdenticalFileChecker.java`

The permanent file identity remains based on the user's existing file-size plus three-slice SHA-256 fingerprint and is not changed by this feature.
