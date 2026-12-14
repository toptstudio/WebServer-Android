# Screenshots9 TXT Editor and JAR Archive Support

## Changes
- Standalone text-file edit mode now expands the preview modal to a near-full-height editor. Normal text preview remains unchanged. The toolbar and Save/Cancel footer remain outside the scrollable editor area.
- `.jar` files now use the existing ZIP-compatible archive browser and archive rewrite operations.
- `META-INF/MANIFEST.MF` and `.SF` entries are recognized as text so they can be viewed and edited within a writable JAR archive.
- The JAR viewer displays a concise warning that editing a signed JAR invalidates its existing digital signature.
- JAR MIME type remains `application/java-archive`; `.mf` and `.sf` entries use `text/plain`.

## Preserved
- PDF preview behavior was not changed.
- Normal ZIP and APK archive behavior was not changed.
- UploadHandler, ChunkedUploadManager, and IdenticalFileChecker are unchanged.
- Three-slice SHA-256 identity, permanent content-derived folder names, duplicate detection, and chunk resume behavior are unchanged.

## Verification
- 84 regression tests passed across the project.
- Five standalone picker/server/settings checks passed.
- New Screenshots9-specific checks: 5/5 passed.
- JavaScript syntax check passed.
- 82 resource XML files parsed successfully.
- Java compilation, D8, APK packaging and v1/v2/v3 signing passed.
- JAR read/rewrite smoke test passed.
- Package ID and signing certificate match the previous APK.

Physical-device/browser rendering has not been tested in this build environment.
