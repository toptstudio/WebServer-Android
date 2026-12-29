#!/usr/bin/env python3
"""Regression tests for token-safe Java source compaction."""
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

    def test_removes_redundant_indentation_and_spaces(self):
        source = "class A {\n    int value = 1 + 2;\n}\n"
        self.assertEqual(self.compact(source), "class A{\nint value=1+2;\n}\n")

    def test_preserves_string_with_comment_markers_and_whitespace(self):
        source = 'class A { String s = " // keep this  **#** "; }\n'
        compacted = self.compact(source)
        self.assertIn('" // keep this  **#** "', compacted)

    def test_preserves_character_literal_and_escape(self):
        char_literal = "'x'"
        source = "class A { char value = " + char_literal + "; }\n"
        compacted = self.compact(source)
        self.assertIn(char_literal, compacted)

    def test_preserves_text_block_contents(self):
        source = 'class A { String s = """\n  exact  spacing // text\n  """; }\n'
        compacted = self.compact(source)
        self.assertIn('"""\n  exact  spacing // text\n  """', compacted)

    def test_preserves_generic_closing_tokens(self):
        source = "class A { java.util.List<java.util.List<String>> values; }\n"
        compacted = self.compact(source)
        self.assertIn("String>>values", compacted)

    def test_keeps_operator_token_boundaries(self):
        source = "class A { int x = a + +b; int y = c - -d; boolean z = a < <b; }\n"
        compacted = self.compact(source)
        self.assertIn("a+ +b", compacted)
        self.assertIn("c- -d", compacted)
        self.assertIn("a< <b", compacted)

    def test_keeps_numeric_literal_boundaries(self):
        source = "class A { double x = 1 .toString().length(); }\n"
        compacted = self.compact(source)
        self.assertIn("1 .toString", compacted)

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

    def test_preserves_non_ai_source_comments(self):
        source = "class A { // useful implementation note\n int x; }\n"
        compacted = self.compact(source)
        self.assertIn("useful implementation note", compacted)
        self.assertIn("int x;", compacted)

    def test_preserves_javadocs_and_license_comments(self):
        source = (
            "/** Public API contract. */\n"
            "/* SPDX-License-Identifier: MIT */\n"
            "class A { }\n"
        )
        compacted = self.compact(source)
        self.assertIn("/** Public API contract. */", compacted)
        self.assertIn("SPDX-License-Identifier: MIT", compacted)

    def test_preserves_original_newline_count(self):
        source = "class A {\n\n  int x;\n}\n"
        self.assertEqual(self.compact(source).count("\n"), source.count("\n"))

    def test_compacts_safe_unicode_escapes_inside_literals(self):
        source = r'class A { String nul = "\u0000"; }' + "\n"
        source += "class B { char mark = '" + r"\u2014" + "'; }\n"
        compacted = self.compact(source)
        self.assertIn(r'"\u0000"', compacted)
        self.assertIn(r"'\u2014'", compacted)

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


    def test_preserves_crlf_line_terminators(self):
        source = "class A {\r\n  int value = 1 + 2;\r\n}\r\n"
        self.assertEqual(self.compact(source), "class A{\r\nint value=1+2;\r\n}\r\n")

    def test_preserves_cr_only_line_terminators_and_line_comments(self):
        source = "// keep comment\rclass A {\r  int value = 1 + 2;\r}\r"
        self.assertEqual(
            self.compact(source),
            "// keep comment\rclass A{\rint value=1+2;\r}\r",
        )

    def test_compaction_is_idempotent(self):
        source = (
            "class A {\n"
            "  // keep this comment\n"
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
