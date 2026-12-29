#!/usr/bin/env python3
"""Regression tests for the staged, reversible Java source unminifier."""
import importlib.util
import os
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).with_name("unminify-java-source.py")
SPEC = importlib.util.spec_from_file_location("unminify_java_source", SCRIPT)
UNMINIFIER = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(UNMINIFIER)


class JavaSourceUnminifierTests(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory()
        self.root = Path(self.temporary.name)
        self.source_root = self.root / "src"
        self.source_root.mkdir()
        self.bin_root = self.root / "bin"
        self.bin_root.mkdir()
        self.java = self.bin_root / "java"
        self.java.write_text(
            "#!/usr/bin/env python3\n"
            "import os, re, sys\n"
            "from pathlib import Path\n"
            "if os.environ.get('FAKE_FORMAT_FAIL') == '1': sys.exit(9)\n"
            "for name in sys.argv[4:]:\n"
            "    path=Path(name)\n"
            "    text=path.read_text(encoding='utf-8')\n"
            "    text=re.sub(r'\\s*([{};])\\s*',r'\\1\\n',text)\n"
            "    text=re.sub(r'\\n+', '\\n', text).strip()+'\\n'\n"
            "    path.write_text(text,encoding='utf-8')\n",
            encoding="utf-8",
        )
        self.java.chmod(0o755)
        self.jar = self.root / "google-java-format.jar"
        self.jar.write_bytes(b"test formatter placeholder")
        self.original_path = os.environ.get("PATH", "")
        os.environ["PATH"] = str(self.bin_root) + os.pathsep + self.original_path
        os.environ.pop("FAKE_FORMAT_FAIL", None)

    def tearDown(self):
        os.environ["PATH"] = self.original_path
        os.environ.pop("FAKE_FORMAT_FAIL", None)
        self.temporary.cleanup()

    def test_restores_spacing_and_line_breaks(self):
        source = self.source_root / "Example.java"
        source.write_text("class Example{int value=1;}", encoding="utf-8")
        count, before, after, changed = UNMINIFIER.unminify_roots(
            [self.source_root], self.jar, java_command=str(self.java)
        )
        formatted = source.read_text(encoding="utf-8")
        self.assertEqual(count, 1)
        self.assertEqual(changed, 1)
        self.assertGreater(after, before)
        self.assertIn("\n", formatted)
        self.assertIn("class Example", formatted)

    def test_check_mode_never_writes(self):
        source = self.source_root / "Example.java"
        original = "class Example{int value=1;}"
        source.write_text(original, encoding="utf-8")
        UNMINIFIER.unminify_roots(
            [self.source_root], self.jar, write=False, java_command=str(self.java)
        )
        self.assertEqual(source.read_text(encoding="utf-8"), original)

    def test_formatter_failure_does_not_partially_modify_sources(self):
        first = self.source_root / "A.java"
        second = self.source_root / "B.java"
        first.write_text("class A{int a=1;}", encoding="utf-8")
        second.write_text("class B{int b=2;}", encoding="utf-8")
        originals = {first: first.read_bytes(), second: second.read_bytes()}
        os.environ["FAKE_FORMAT_FAIL"] = "1"
        with self.assertRaises(RuntimeError):
            UNMINIFIER.unminify_roots(
                [self.source_root], self.jar, java_command=str(self.java)
            )
        self.assertEqual(first.read_bytes(), originals[first])
        self.assertEqual(second.read_bytes(), originals[second])


if __name__ == "__main__":
    unittest.main()
