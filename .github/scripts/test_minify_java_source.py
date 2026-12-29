#!/usr/bin/env python3
"""Regression tests for token-safe Java source compaction."""
import importlib.util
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

if __name__ == "__main__":
    unittest.main()
