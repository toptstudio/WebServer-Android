# Screenshot-driven website UI cleanup

This update applies only the requested web-interface changes from `Screenshots.zip`.

## PDF preview
- Preview uses the original same-origin PDF URL in an iframe instead of fetching the PDF into a `blob:` URL.
- This lets supported mobile browsers use their native PDF renderer; the existing Open in new tab and Download controls remain available.
- The same direct-URL behavior is used for PDF entries opened from ZIP/APK archives.

## Archive / APK viewer
- Removed the archive overview card containing the Archive Browser / Android package inspector heading, filename, file/folder totals, expanded/compressed sizes and type badge.
- Removed the decorative APK structure chips for AndroidManifest, DEX, resources, assets and native libraries.
- Preserved archive breadcrumbs, search, sort, filters, content rows, entry previews, file downloads, extraction and the existing compiled-binary explanation for APK internals.
- The archive content area now scrolls below the fixed preview filename/action header. The preview modal has a bounded full-height layout to prevent top clipping on mobile.

## Website header
- Removed the additional Local Server banner beneath the search field because the address is already available in the sidebar.
- Preserved the sidebar's existing connection/address card and all server behavior.

## Explicitly out of scope
- Upload panel states, upload retry/error behavior and controls were not changed.
- Upload code, three-slice SHA-256 identity, permanent content folder naming, duplicate detection and resumable chunk storage were not changed.
- Local/SSH server lifecycle, storage permissions and file operations were not changed.

## Validation
- JavaScript syntax validation.
- Screenshot-specific regression checks.
- Existing project regression suite.
- Android resource parsing, Java compilation, D8 packaging, APK signing and integrity checks.
