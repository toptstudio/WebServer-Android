#!/usr/bin/env python3
"""Exercise the multipart file-body boundary carry-over used by UploadHandler."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
UPLOAD = (ROOT / "src/studio/topt/webserver/server/UploadHandler.java").read_text()


def index_of_boundary(buf: bytes, pattern: bytes) -> int:
    start = 0
    while True:
        idx = buf.find(pattern, start)
        if idx < 0:
            return -1
        line_start = idx == 0 or buf[idx - 1] == 10 or (idx >= 2 and buf[idx - 2:idx] == b"\r\n")
        suffix_at = idx + len(pattern)
        suffix = buf[suffix_at:suffix_at + 2]
        if line_start and (suffix == b"--" or suffix == b"\r\n"):
            return idx
        start = idx + 1


def extract_file_body(body: bytes, boundary: bytes, read_size: int) -> bytes:
    """Port the Java inFileData carry-over loop, starting after part headers."""
    delimiter = b"--" + boundary
    overlap = b""
    pos = 0
    output = bytearray()
    while pos < len(body):
        data = body[pos:pos + read_size]
        pos += len(data)
        chunk = overlap + data
        overlap = b""

        boundary_idx = index_of_boundary(chunk, delimiter)
        if boundary_idx >= 0:
            # The CRLF immediately before the delimiter belongs to multipart framing.
            end_idx = boundary_idx
            if end_idx >= 2 and chunk[end_idx - 2:end_idx] == b"\r\n":
                end_idx -= 2
            output.extend(chunk[:end_idx])
            suffix = chunk[boundary_idx + len(delimiter):]
            if not suffix.startswith(b"--"):
                raise AssertionError("expected final multipart delimiter")
            return bytes(output)

        safe_len = len(chunk)
        keep = len(delimiter) + 4
        if safe_len > keep:
            output.extend(chunk[:safe_len - keep])
            overlap = chunk[safe_len - keep:]
        else:
            overlap = chunk

    raise EOFError("multipart body truncated before final boundary")


class MultipartBoundarySimulation(unittest.TestCase):
    def setUp(self):
        self.boundary = b"----WebKitFormBoundary-UnitTest-9a7"
        self.payload = bytes((i * 73 + 19) % 256 for i in range(131_071))
        self.body = self.payload + b"\r\n--" + self.boundary + b"--\r\n"

    def test_boundary_at_every_read_alignment(self):
        for size in list(range(1, 96)) + [127, 255, 1023, 4093, 4096, 8191, 16384]:
            actual = extract_file_body(self.body, self.boundary, size)
            self.assertEqual(actual, self.payload, f"failed for read size {size}")

    def test_source_retains_delimiter_prefix_and_closing_suffix(self):
        self.assertIn("int keep = boundaryDelim.length + 4", UPLOAD)
        self.assertIn("if (!finalBoundarySeen) throw new EOFException", UPLOAD)
        self.assertIn("completedChunkData.length != expectedSize", UPLOAD)
        self.assertIn("boolean validSuffix = (buf[suffix] == '-' && buf[suffix + 1] == '-')", UPLOAD)
        self.assertIn("|| (buf[suffix] == '\\r' && buf[suffix + 1] == '\\n')", UPLOAD)

    def test_truncated_body_is_rejected(self):
        truncated = self.payload + b"\r\n--" + self.boundary[:12]
        with self.assertRaises(EOFError):
            extract_file_body(truncated, self.boundary, 7)

    def test_truncated_request_does_not_commit_partial_chunk(self):
        method_start = UPLOAD.index("private static String processChunksUpload(")
        method_end = UPLOAD.index("private static long drainRemainingBody(", method_start)
        method = UPLOAD[method_start:method_end]
        self.assertLess(method.index("if (!finalBoundarySeen)"), method.index("writeChunkAtomically("))
        self.assertNotIn("finally {\n            if (chunkDataBuffer", method)


if __name__ == "__main__":
    unittest.main(verbosity=2)
