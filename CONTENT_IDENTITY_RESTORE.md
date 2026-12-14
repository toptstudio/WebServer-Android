# Stable content identity for chunked uploads

The upload folder is now named using the existing browser/server sample fingerprint and full file size:

`<sha256-of-existing-sample-bytes>_<total-file-size>`

For files larger than 10 MiB, the existing browser samples the first 1 MiB, middle 1 MiB and last 1 MiB, concatenates those three slices, and the server applies SHA-256 to those exact bytes. For smaller files, the existing preflight sends the complete file and the existing SHA-256 is calculated over the complete bytes. No sampling, identical-file detection, or SHA-256 algorithm was replaced.

Resume matching requires exact file size, chunk count and sample SHA-256. Filename and modification time are metadata only. When identical content is selected with a new filename, the manifest name is updated while the stable folder identity and saved chunks remain unchanged.

The HTTP query parameter named `token` is retained only for compatibility with the existing browser/server routes. Its value is the stable content folder name, not a random UUID or a newly generated session ID. Concurrent locks are also keyed by this content identity.

Legacy UUID-named folders are searched using their saved content fingerprint and migrated to the deterministic folder name when it is safe. For SAF-backed chunk storage, the physical chunk directory and `chunk_temp_location.json` mapping are moved together. If a migration cannot be completed safely, the old folder is preserved and reused rather than deleting or overwriting partial data.

No random UUIDs are generated anywhere in the upload pipeline. Normal-upload staging names are deterministic from the destination filename and guarded by a per-destination lock. Chunk-write staging names are deterministic (`chunk_NNNNN.dat.part`) and guarded by the per-content upload lock. Reassembly staging names are deterministic from the permanent content-folder key and guarded by a per-content reassembly lock. The old UUID-folder compatibility path exists only to recover and migrate data created by earlier builds; it does not generate or use new UUID identities.
