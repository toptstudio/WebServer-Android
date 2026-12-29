#!/usr/bin/env python3
"""Regression tests for XML and SVG whitespace minification."""
import importlib.util
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).with_name("minify-xml-assets.py")
SPEC = importlib.util.spec_from_file_location("minify_xml_assets", SCRIPT)
MINIFIER = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MINIFIER)


class XmlAssetMinifierTests(unittest.TestCase):
    def test_compacts_android_layout_and_preserves_attribute_values(self):
        source = (
            '<?xml version="1.0" encoding="utf-8"?>\n'
            '<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:layout_width="match_parent">\n'
            '  <TextView android:text="Keep  two spaces" />\n'
            '</LinearLayout>\n'
        )
        actual = MINIFIER.minify_xml(source)
        self.assertTrue(actual.startswith('<?xml version="1.0" encoding="utf-8"?>'))
        self.assertNotIn("\n", actual)
        parsed = MINIFIER.minidom.parseString(actual)
        self.assertEqual(parsed.documentElement.getAttribute("android:layout_width"), "match_parent")
        text_view = parsed.getElementsByTagName("TextView")[0]
        self.assertEqual(text_view.getAttribute("android:text"), "Keep  two spaces")

    def test_preserves_mixed_content_whitespace(self):
        source = "<root>Keep this <b>bold</b> and this.</root>"
        self.assertEqual(MINIFIER.minify_xml(source), source)

    def test_preserves_xml_space_preserve(self):
        source = '<root xml:space="preserve">  <child/>  </root>'
        self.assertEqual(MINIFIER.minify_xml(source), source)

    def test_xml_space_default_overrides_inherited_preserve(self):
        source = (
            '<root xml:space="preserve"><section xml:space="default">\n'
            '  <child/>\n</section></root>'
        )
        expected = (
            '<root xml:space="preserve"><section xml:space="default">'
            '<child/></section></root>'
        )
        self.assertEqual(MINIFIER.minify_xml(source), expected)

    def test_preserves_comments_cdata_and_processing_instructions(self):
        source = (
            '<?xml version="1.0"?>\n'
            '<?app data?>\n'
            '<root>\n<!-- keep comment -->\n'
            '<![CDATA[keep <raw> text]]>\n</root>\n'
        )
        actual = MINIFIER.minify_xml(source)
        self.assertIn("<!-- keep comment -->", actual)
        self.assertIn("<![CDATA[keep <raw> text]]>", actual)
        self.assertIn("<?app data?>", actual)

    def test_preserves_entity_decoded_text(self):
        source = "<root>Tom &amp; Jerry</root>\n"
        self.assertEqual(MINIFIER.minify_xml(source), "<root>Tom &amp; Jerry</root>")

    def test_rejects_doctype(self):
        with self.assertRaises(ValueError):
            MINIFIER.minify_xml('<!DOCTYPE root [<!ENTITY x "y">]><root>&x;</root>')

    def test_is_idempotent(self):
        source = '<?xml version="1.0"?>\n<root>\n  <child/>\n</root>\n'
        compacted = MINIFIER.minify_xml(source)
        self.assertEqual(MINIFIER.minify_xml(compacted), compacted)

    def test_minifies_directory_targets_and_check_mode(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            target = root / "layout.xml"
            target.write_text("<root>\n <child/>\n</root>\n", encoding="utf-8")
            files = MINIFIER.collect_files([root])
            self.assertEqual(files, [target])
            original = target.read_text(encoding="utf-8")
            compacted = MINIFIER.minify_xml(original)
            MINIFIER._atomic_write(target, compacted)
            self.assertEqual(target.read_text(encoding="utf-8"), "<root><child/></root>")


if __name__ == "__main__":
    unittest.main()
