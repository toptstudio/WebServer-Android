#!/usr/bin/env python3
"""Tests for parsing and rewriting literal-only Java string constants."""
import importlib.util
import unittest
from pathlib import Path

SCRIPT = Path(__file__).with_name("minify-embedded-assets.py")
SPEC = importlib.util.spec_from_file_location("minify_embedded_assets", SCRIPT)
MINIFIER = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MINIFIER)


class EmbeddedAssetMinifierTests(unittest.TestCase):
    def test_parses_concatenated_java_string_literals(self):
        source = 'class A { static final String CSS = "body{" + "color:red}" + ";"; }'
        value, _, _ = MINIFIER.parse_java_constant(source, "CSS")
        self.assertEqual(value, "body{color:red};")

    def test_decodes_java_escapes(self):
        source = 'class A { static final String HTML = "<p>one\\ntwo</p>"; }'
        value, _, _ = MINIFIER.parse_java_constant(source, "HTML")
        self.assertEqual(value, "<p>one\ntwo</p>")

    def test_replaces_constant_without_touching_neighbor(self):
        source = (
            'class A {\n'
            '  static final String CSS = "body {" + " color: red; }";\n'
            '  static final String OTHER = "keep";\n'
            '}\n'
        )
        updated, _ = MINIFIER.replace_java_constant(source, "CSS", "body{color:red}")
        self.assertIn('static final String OTHER = "keep";', updated)
        value, _, _ = MINIFIER.parse_java_constant(updated, "CSS")
        self.assertEqual(value, "body{color:red}")

    def test_rejects_non_literal_java_expression(self):
        source = 'class A { static final String HTML = prefix + "text"; }'
        with self.assertRaises(ValueError):
            MINIFIER.parse_java_constant(source, "HTML")


if __name__ == "__main__":
    unittest.main()
