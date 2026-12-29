#!/usr/bin/env python3
"""Regression tests for token-safe Java source minification."""
import importlib.util
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).with_name("minify-java-source.py")
SPEC = importlib.util.spec_from_file_location("minify_java_source", SCRIPT)
MINIFIER = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MINIFIER)


class JavaSourceMinifierTests(unittest.TestCase):
    def compact(self, source):
        return MINIFIER.compact_java(source)

    def test_removes_all_insignificant_spaces_and_line_breaks(self):
        source = "class A {\n    int value = 1 + 2;\n}\n"
        self.assertEqual(self.compact(source), "class A{int value=1+2;}\n")

    def test_preserves_string_contents_and_comment_markers(self):
        source = 'class A { String s = " // keep this  **#** "; }\n'
        compacted = self.compact(source)
        self.assertIn('" // keep this  **#** "', compacted)

    def test_preserves_character_literal_and_escape(self):
        source = "class A { char value = 'x'; }\n"
        self.assertEqual(self.compact(source), "class A{char value='x';}\n")

    def test_preserves_text_block_contents_and_line_breaks(self):
        source = 'class A { String s = """\n  exact  spacing // text\n  """; }\n'
        compacted = self.compact(source)
        self.assertIn('"""\n  exact  spacing // text\n  """', compacted)

    def test_preserves_generic_closing_tokens(self):
        source = "class A { java.util.List<java.util.List<String>> values; }\n"
        self.assertEqual(
            self.compact(source),
            "class A{java.util.List<java.util.List<String>>values;}\n",
        )

    def test_keeps_operator_token_boundaries(self):
        source = "class A { int x = a + +b; int y = c - -d; boolean z = a < <b; }\n"
        compacted = self.compact(source)
        self.assertIn("a+ +b", compacted)
        self.assertIn("c- -d", compacted)
        self.assertIn("a< <b", compacted)
        self.assertNotIn("\n", compacted.rstrip("\n"))

    def test_keeps_numeric_literal_boundaries(self):
        source = "class A { double x = 1 .toString().length(); }\n"
        self.assertIn("1 .toString", self.compact(source))

    def test_preserves_codeql_and_security_comments(self):
        source = (
            "class A {\n"
            "  // codeql[java/user-controlled-bypass]\n"
            "  // RFC 6455 requires SHA-1 for this handshake.\n"
            "  void f() {}\n"
            "}\n"
        )
        compacted = self.compact(source)
        self.assertIn("codeql[java/user-controlled-bypass]", compacted)
        self.assertIn("RFC 6455 requires SHA-1", compacted)
        self.assertIn("\n", compacted)

    def test_preserves_comments_that_explain_code_behavior(self):
        source = "class A { // The method returns this result to the caller.\n int x; }\n"
        compacted = self.compact(source)
        self.assertIn("The method returns this result", compacted)

    def test_removes_ai_and_non_code_narration_comments(self):
        source = (
            "class A {\n"
            "  // Updated by ChatGPT after the fix.\n"
            "  // Added this section.\n"
            "  // This is just a note for the reader.\n"
            "  int x;\n"
            "}\n"
        )
        compacted = self.compact(source)
        self.assertNotIn("ChatGPT", compacted)
        self.assertNotIn("Added this section", compacted)
        self.assertNotIn("just a note", compacted)
        self.assertEqual(compacted, "class A{int x;}\n")

    def test_removes_nontechnical_block_comments(self):
        source = "class A { /* temporary editing note */ int x; }\n"
        compacted = self.compact(source)
        self.assertNotIn("temporary editing note", compacted)
        self.assertEqual(compacted, "class A{int x;}\n")

    def test_preserves_javadocs_and_license_comments(self):
        source = (
            "/** Public API contract. */\n"
            "/* SPDX-License-Identifier: MIT */\n"
            "class A { }\n"
        )
        compacted = self.compact(source)
        self.assertIn("/** Public API contract. */", compacted)
        self.assertIn("SPDX-License-Identifier: MIT", compacted)

    def test_preserves_todo_and_compiler_directives(self):
        source = (
            "class A {\n"
            " // TODO: validate the token.\n"
            " //noinspection deprecation\n"
            " void f() {}\n"
            "}\n"
        )
        compacted = self.compact(source)
        self.assertIn("TODO: validate the token", compacted)
        self.assertIn("noinspection deprecation", compacted)

    def test_rejects_unicode_escape_that_changes_comment_boundaries(self):
        source = "class A { " + r"\u002f" + r"\u002f comment }" + "\n"
        with self.assertRaises(ValueError):
            self.compact(source)

    def test_rejects_unicode_escape_that_changes_literal_delimiters(self):
        source = 'class A { String value = "' + r"\u0022" + '"; }\n'
        with self.assertRaises(ValueError):
            self.compact(source)

    def test_rejects_unicode_escape_inside_comments(self):
        source = "class A { // " + r"\u000a" + " code }\n"
        with self.assertRaises(ValueError):
            self.compact(source)

    def test_minification_is_idempotent(self):
        source = (
            "class A {\n"
            "  // The API method returns the parsed value.\n"
            '  String value = "a  b";\n'
            "  int count = 1 + 2;\n"
            "}\n"
        )
        once = self.compact(source)
        self.assertEqual(self.compact(once), once)

    def test_preflight_prevents_partial_writes(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            safe = root / "Safe.java"
            unsafe = root / "Unsafe.java"
            original_safe = "class Safe {\n  int value = 1;\n}\n"
            original_unsafe = "class Unsafe { // " + r"\u000a" + "\n}\n"
            safe.write_text(original_safe, encoding="utf-8")
            unsafe.write_text(original_unsafe, encoding="utf-8")

            files, before, after, skipped, details = MINIFIER.minify_roots([root])

            self.assertEqual(files, 2)
            self.assertEqual(len(skipped), 1)
            self.assertGreaterEqual(before, after)
            self.assertTrue(details)
            self.assertEqual(safe.read_text(encoding="utf-8"), original_safe)
            self.assertEqual(unsafe.read_text(encoding="utf-8"), original_unsafe)

    def test_check_mode_does_not_write_files(self):
        with tempfile.TemporaryDirectory() as directory:
            source_path = Path(directory) / "Sample.java"
            original = "class Sample {\n  int value = 1 + 2;\n}\n"
            source_path.write_text(original, encoding="utf-8")
            MINIFIER.minify_roots([source_path], write=False)
            self.assertEqual(source_path.read_text(encoding="utf-8"), original)


if __name__ == "__main__":
    unittest.main()
