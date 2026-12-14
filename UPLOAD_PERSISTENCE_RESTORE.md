# Resumable upload persistence restoration

This source snapshot follows the project's resumable upload design described in the canonical GitHub README:
https://github.com/toptstudio/WebServer-Android/blob/Local-Mode/README.md

## Preserved upload format

- Chunk size remains `10 * 1024 * 1024` bytes.
- Each upload has a `manifest.json` containing the original filename, total chunk count, and total file size.
- Completed chunk files keep the existing `chunk_00000.dat` naming scheme.
- The temp-location mapping remains persisted so SAF-backed uploads can locate their chunk storage after app restart.
- Finalization verifies each expected chunk length and reports missing chunk indexes without discarding completed chunks.

## Persistence behavior

There is no automatic inactivity expiry and no timer that deletes a partial upload after a failed/incomplete finalize request. Partial chunks and their manifest remain until the upload is successfully reassembled or the user/underlying storage explicitly removes them.

The normal successful reassembly path still removes temporary chunk data and its temp-location mapping. Data cannot survive external events such as the user formatting/removing the selected storage, a provider revoking access, or the underlying filesystem losing data.

## Lock behavior

The original filename-level lock in the supplied WSM source is retained: it prevents two separate sessions from simultaneously uploading the same destination filename, and is released after successful finalization. The per-token `ReentrantLock` is also retained to serialize chunk writes and finalization for one upload token. Neither lock expires or deletes staged data.

## Changes made in this correction

- Removed the 10-minute inactivity lease introduced in the previous stability pass.
- Removed the old 30-second missing-chunk cleanup timer from the supplied WSM implementation because it could delete a partial upload shortly after a finalize attempt reported missing chunks.
- Restored the filename-lock preflight lifecycle from the supplied WSM source instead of the later atomic reservation rewrite.
- Left the GitHub README untouched; it was read-only inspected to confirm the intended resumable-upload behavior.
