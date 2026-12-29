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
    def test_normalizes_only_whitespace_after_document_end(self):
        source = "<html><body><pre>keep this  </pre></body></html>  \t\r\n"
        expected = "<html><body><pre>keep this  </pre></body></html>\n"
        self.assertEqual(MINIFIER.normalize_html_eof(source), expected)

    def test_adds_newline_when_minified_html_has_no_final_newline(self):
        self.assertEqual(MINIFIER.normalize_html_eof("</html>"), "</html>\n")

    def test_parses_concatenated_java_string_literals(self):
        source = 'class A { static final String CSS = "body{" + "color:red}" + ";"; }'
        value, _, _ = MINIFIER.parse_java_constant(source, "CSS")
        self.assertEqual(value, "body{color:red};")

    def test_decodes_java_escapes(self):
        source = 'class A { static final String HTML = "<p>one' + chr(92) + 'ntwo</p>"; }'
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

    def test_round_trips_embedded_web_icon_expressions(self):
        source = (
            'class A { static final String FRAG_TOP = "<button>" + '
            'WebIcons.MENU_TOGGLE + "</button>"; }'
        )
        pieces, _, _ = MINIFIER.parse_java_template_constant(source, "FRAG_TOP")
        expressions = {}
        marker_index = [0]
        marked = MINIFIER.make_template_fragment(pieces, expressions, marker_index)
        restored, seen = MINIFIER.restore_template_fragment(marked, expressions)
        self.assertEqual(seen, ["E000"])
        rebuilt, _ = MINIFIER.replace_java_template_constant(source, "FRAG_TOP", restored)
        reparsed, _, _ = MINIFIER.parse_java_template_constant(rebuilt, "FRAG_TOP")
        self.assertEqual(reparsed, pieces)

    def test_restores_html_comment_expression_markers(self):
        expressions = {"E000": "WebIcons.MENU_TOGGLE"}
        html = "<!--WEBUI_JAVA_EXPR_E000-->"
        pieces, seen = MINIFIER.restore_template_fragment(html, expressions)
        self.assertEqual(seen, ["E000"])
        self.assertEqual(pieces, [("expr", "WebIcons.MENU_TOGGLE")])

    def test_rejects_non_literal_java_expression(self):
        source = 'class A { static final String HTML = prefix + "text"; }'
        with self.assertRaises(ValueError):
            MINIFIER.parse_java_constant(source, "HTML")


if __name__ == "__main__":
    unittest.main()
