# Screenshots2 approved UI fixes

This update implements only the approved UI issues from Screenshots2.zip.

## Browser UI
- Archive list mode uses content-sized modal height for short lists and a bounded scroll region for long lists.
- Archive entry mode uses the full-height preview surface.
- APK/archive filter chips use a neutral selected state rather than a strong blue highlight.
- Archive entry navigation now separates the Back to list control from a two-line, safely wrapping entry path.
- Normal text previews are top-aligned and independently scrollable so the first source line is not clipped.

## PDF preview
- Standalone PDF responses explicitly use `application/pdf` and inline content disposition.
- Standalone PDF byte-range reads handle streams whose `skip()` implementation is incomplete.
- PDF entries inside ZIP/APK archives are materialized into the app's private cache to provide known content length and seekable byte-range responses to Chrome's PDF viewer.
- Archive PDF cache entries are keyed by archive path, archive size, source modification time and entry path, and stale entries are pruned after seven days.
- Archive PDF responses support `206 Partial Content`, `Content-Range`, `Accept-Ranges`, exact `Content-Length`, inline disposition and HEAD requests.
- The file-browser page policy allows same-origin PDF frames and Chrome's internal PDF viewer scheme.

## Protected behavior
- `UploadHandler.java`, `ChunkedUploadManager.java`, and `IdenticalFileChecker.java` are unchanged byte-for-byte from the Screenshots2 base source.
- The three-slice SHA-256 + file-size content identity, duplicate detection, upload folder naming and resume matching are unchanged.
- Upload panel UI and upload retry behavior are unchanged.
- APK file/folder row design, navigation, search, filters, sorting, download and extraction behavior remain functional.
