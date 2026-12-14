# Resumable upload recovery and network stability fix

## Evidence reviewed

- The supplied `chunk_temp_location.json` records a staged upload of 391,724,280 bytes and maps its temporary chunk data to `/storage/emulated/0/Web Server`.
- The supplied network log shows the app changing its displayed/listener IP repeatedly between `192.168.0.100`, `10.10.197.76`, and `10.138.160.21` over a short interval.
- The log does not contain the browser's actual HTTP response or a server-side chunk exception, so it does not prove which individual request failed. It does show a network-address transition pattern that is capable of interrupting active TCP uploads.

## Root causes found in the project

1. The network monitor selected an address from interface enumeration and could switch between Wi-Fi and cellular candidates while the preferred address was still assigned. `ServerService.onIpChanged()` restarts the listening server on every selected IP change; `Server.stopServer()` closes all accepted client sockets. An in-progress chunk request was therefore cut off by the server's own IP refresh.
2. The browser retried HTTP 503 responses but treated normal XHR network errors and timeouts as fatal. Interrupted preflight, chunk, direct-upload, and finalize requests did not all recover.
3. The finalization handler attempted `uploadChunksInParallel(...).then(...)`, but the worker-pool helper did not return a Promise. The missing-chunk repair path therefore could not work correctly.
4. New chunked preflights used random UUID folder names. The restored design uses a stable content-derived folder name, built from the exact existing sample SHA-256 and full file size. Matching ignores filename and modification time; only file size, chunk count and sample fingerprint determine a resume match.
5. Multipart parsing could save partial request data while acknowledging a chunk. A truncated body could be mistaken for a successfully uploaded chunk.
6. Resume preflight used the new-upload free-space reservation (2.2 times the full file size) before it knew whether an existing session could be resumed. This could reject a resume despite most chunks already being stored.

## Changes made

- Keep the currently selected address while it is still assigned and the new candidate is of equal or lower network priority. Switch only when a higher-priority interface appears or the current address disappears. This prevents unnecessary listener restarts caused by unstable interface enumeration.
- Retry transient XHR network errors, timeouts, and retryable HTTP statuses for preflight, direct uploads, raw chunk uploads, and finalization.
- Send 10 MB chunks as raw `application/octet-stream` bodies instead of multipart forms.
- Validate each chunk's exact expected byte count, write to a `.part` file, flush/sync when possible, and only commit it as a completed `.dat` chunk after the full body arrives.
- Return a real Promise from the parallel chunk worker pool and use it to upload chunks reported missing by finalization before retrying finalization.
- Store file identity metadata in each upload manifest and search persisted upload folders on preflight. Reselecting the same file reuses the matching session and uploads only missing chunks.
- Apply the larger free-space reservation only to a new upload. A resumed upload checks only that there is enough space for final reassembly; existing chunks are not deleted when a space check fails.
- Preserve incomplete sessions; no inactivity expiry was added.

## Recovery notes

The old staged upload can be resumed only if its manifest and the actual chunk files are still present and accessible. The JSON mapping by itself records where temporary chunks are stored; it does not contain the uploaded file bytes. After installing this build, reselect the exact same source file in the web uploader to let preflight match and recover its saved chunks.

If the source file has changed (name, size, modification time/sample content), the old session may not match and should not be combined with the new file. Keep the old temporary folder until recovery is confirmed; do not manually delete the mapped temp directory while an upload is being recovered.

## Validation

- Python regression tests: 46 passed.
- Browser script syntax: `node --check res/raw/web_ui_script.js` passed.
- Android resource/Java/D8/APK build: passed.
- APK v1/v2/v3 signing verification: passed.
- Application ID and signing certificate match the previous build.
- Physical-device/network-interruption testing was not available in this environment.


Upload identity and staging now use no random UUID generation. The permanent folder key remains `<three-slice sample SHA-256>_<total file size>`. Normal upload, chunk write, and assembly `.part` files use deterministic names protected by locks. Legacy UUID-named directories are only read for backward-compatible recovery and migration.
