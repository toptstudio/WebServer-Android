#!/usr/bin/env python3
"""Regression tests for language-aware AI narration cleanup."""
import importlib.util
import unittest
from pathlib import Path

SCRIPT = Path(__file__).with_name("clean-ai-comments.py")
SPEC = importlib.util.spec_from_file_location("clean_ai_comments", SCRIPT)
CLEANER = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(CLEANER)


class CleanAiCommentsTests(unittest.TestCase):
    def clean(self, source, name):
        return CLEANER.clean_source(source, name)

    def test_removes_the_user_supplied_authmanager_comment(self):
        source = (
            "catch (Exception invalidHeader) {\n"
            "  // Malformed Basic credentials are still failed authentication attempts.\n"
            '  decoded = "";\n'
            "}\n"
        )
        cleaned, findings = self.clean(source, "AuthManager.java")
        self.assertNotIn("Malformed Basic credentials", cleaned)
        self.assertIn('decoded = "";', cleaned)
        self.assertEqual(len(findings), 1)

    def test_removes_newly_worded_ai_editing_narration(self):
        source = "// Added a new validation helper to this section.\n"
        cleaned, findings = self.clean(source, "AuthManager.java")
        self.assertEqual(cleaned, "\n")
        self.assertEqual(len(findings), 1)

    def test_removes_inline_narration_but_preserves_code(self):
        source = "return true; // Updated this helper\n"
        cleaned, findings = self.clean(source, "AuthManager.java")
        self.assertEqual(cleaned, "return true;\n")
        self.assertEqual(len(findings), 1)

    def test_does_not_scan_java_string_literals(self):
        source = 'String value = "// Added a new helper";\n'
        cleaned, findings = self.clean(source, "AuthManager.java")
        self.assertEqual(cleaned, source)
        self.assertEqual(findings, [])

    def test_preserves_security_documentation(self):
        source = "// Never compare password hashes using ordinary string equality.\n"
        cleaned, findings = self.clean(source, "AuthManager.java")
        self.assertEqual(cleaned, source)
        self.assertEqual(findings, [])

    def test_preserves_todo_fixme_and_codeql_directives(self):
        source = (
            "// TODO: migrate legacy credentials.\n"
            "// FIXME: handle provider outage.\n"
            "// codeql[java/user-controlled-bypass]\n"
        )
        cleaned, findings = self.clean(source, "AuthManager.java")
        self.assertEqual(cleaned, source)
        self.assertEqual(findings, [])

    def test_preserves_license_and_javadoc(self):
        source = (
            "/* SPDX-License-Identifier: Apache-2.0 */\n"
            "/** Validates the authorization header. */\n"
        )
        cleaned, findings = self.clean(source, "AuthManager.java")
        self.assertEqual(cleaned, source)
        self.assertEqual(findings, [])

    def test_removes_inline_css_status_comment(self):
        source = "body { color: red; } /* Updated styles */\n"
        cleaned, findings = self.clean(source, "site.css")
        self.assertEqual(cleaned, "body { color: red; }\n")
        self.assertEqual(len(findings), 1)

    def test_removes_html_status_comment(self):
        source = '<main>Content</main><!-- Changes completed -->\n'
        cleaned, findings = self.clean(source, "index.html")
        self.assertEqual(cleaned, "<main>Content</main>\n")
        self.assertEqual(len(findings), 1)

    def test_preserves_html_attribute_text(self):
        source = '<div title="<!-- Added it -->">Content</div>\n'
        cleaned, findings = self.clean(source, "index.html")
        self.assertEqual(cleaned, source)
        self.assertEqual(findings, [])

    def test_removes_shell_editing_comment(self):
        source = "echo ready # Done it\n"
        cleaned, findings = self.clean(source, "build.sh")
        self.assertEqual(cleaned, "echo ready\n")
        self.assertEqual(len(findings), 1)

    def test_removes_markdown_hash_marker_artifact(self):
        source = "// **#** AI-generated marker **#**\n"
        cleaned, findings = self.clean(source, "file.java")
        self.assertNotIn("**#**", cleaned)
        self.assertEqual(len(findings), 1)

    def test_removes_ai_narration_even_inside_javadoc(self):
        source = "/** Added a new helper for this section. */\nclass A {}\n"
        cleaned, findings = self.clean(source, "A.java")
        self.assertNotIn("Added a new helper", cleaned)
        self.assertIn("class A {}", cleaned)
        self.assertEqual(len(findings), 1)

    def test_preserves_normal_javadoc(self):
        source = "/** Validates the request path. */\nclass A {}\n"
        cleaned, findings = self.clean(source, "A.java")
        self.assertEqual(cleaned, source)
        self.assertEqual(findings, [])

    def test_removes_escaped_ai_markup_comment_artifacts(self):
        source = r"// **\*\*#**\*" + "\n"
        cleaned, findings = self.clean(source, "file.java")
        self.assertNotIn("#", cleaned)
        self.assertEqual(len(findings), 1)

    def test_removes_note_prefixed_ai_editing_narration(self):
        source = "// NOTE: Added a new validation helper for this section.\n"
        cleaned, findings = self.clean(source, "AuthManager.java")
        self.assertEqual(cleaned, "\n")
        self.assertEqual(len(findings), 1)

    def test_preserves_informational_note_comments(self):
        source = "// NOTE: Requests are authenticated before the body is parsed.\n"
        cleaned, findings = self.clean(source, "ServerHandler.java")
        self.assertEqual(cleaned, source)
        self.assertEqual(findings, [])

    def test_removes_duplicated_word_artifact(self):
        source = "// new new section\n"
        cleaned, findings = self.clean(source, "file.js")
        self.assertEqual(cleaned, "\n")
        self.assertEqual(len(findings), 1)


if __name__ == "__main__":
    unittest.main()
