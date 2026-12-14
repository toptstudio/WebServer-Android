# Stability audit — upload persistence correction

## User-owned upload behavior retained

The project README describes 10 MB chunked uploads, a persistent manifest, and resuming after a connection drop, app crash, or device reboot. Partial upload data must not expire because of inactivity.

## Correction in this package

- Removed the newly-added 10-minute inactivity lease and its automatic deletion of chunk folders, manifests, temp-location mappings, and filename reservations.
- Removed automatic deletion after a finalize attempt reports missing chunks. A `MISSING:` response now reports the missing chunk indexes and leaves all saved chunks/manifests in place for a later retry.
- Restored the original filename-lock lifecycle from the supplied WSM source: check for an active same-name upload, store the token after preflight, and release the lock after successful finalization.
- Kept the original per-token mutex behavior from the supplied WSM source. It serializes chunk writes/finalization for one token only; it does not expire or delete data.
- Completed reassembly remains the normal automatic point where temporary chunks, manifest, and temp-location mapping are removed.

## Important boundary

No automatic age-based deletion of partial uploads remains. Data remains available as long as the selected storage and the saved temp-location mapping remain present and accessible. User deletion, external storage removal/formatting, or filesystem/provider loss can still remove it.

## Verification

The build and persistence regression checks are recorded in the delivery summary. The remote GitHub README was fetched read-only and was not modified.
