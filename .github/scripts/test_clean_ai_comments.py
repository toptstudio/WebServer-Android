#!/usr/bin/env python3
"""Regression tests for the exact-status-comment cleaner."""
import importlib.util
import unittest
from pathlib import Path

SCRIPT = Path(__file__).with_name("clean-ai-comments.py")
SPEC = importlib.util.spec_from_file_location("clean_ai_comments", SCRIPT)
CLEANER = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(CLEANER)


class CleanAiCommentsTests(unittest.TestCase):
    def test_removes_standalone_java_status_comment(self):
        self.assertIsNone(CLEANER.clean_line("    // Added it\n", ".java"))

    def test_removes_inline_java_status_comment(self):
        self.assertEqual(
            CLEANER.clean_line("return true; // Updated this\n", ".java"),
            "return true;\n",
        )

    def test_preserves_status_text_inside_java_string(self):
        line = 'String value = "// Added it";\n'
        self.assertEqual(CLEANER.clean_line(line, ".java"), line)

    def test_preserves_security_explanation(self):
        line = "// Malformed Basic credentials still count as failed attempts.\n"
        self.assertEqual(CLEANER.clean_line(line, ".java"), line)

    def test_preserves_codeql_directive(self):
        line = "// codeql[java/user-controlled-bypass]\n"
        self.assertEqual(CLEANER.clean_line(line, ".java"), line)

    def test_removes_inline_shell_status_comment(self):
        self.assertEqual(
            CLEANER.clean_line("echo ready # Done it\n", ".sh"),
            "echo ready\n",
        )

    def test_removes_inline_css_status_comment(self):
        self.assertEqual(
            CLEANER.clean_line("body { color: red; } /* Added it */\n", ".css"),
            "body { color: red; }\n",
        )

    def test_removes_standalone_html_status_comment(self):
        self.assertIsNone(CLEANER.clean_line("<!-- Added it -->\n", ".html"))


if __name__ == "__main__":
    unittest.main()
