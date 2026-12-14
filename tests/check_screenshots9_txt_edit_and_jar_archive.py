#!/usr/bin/env python3
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
JS = (ROOT / 'res/raw/web_ui_script.js').read_text()
CSS = (ROOT / 'src/studio/topt/webserver/web/WebUiCss.java').read_text()
MIME = (ROOT / 'src/studio/topt/webserver/server/MimeMap.java').read_text()
SERVER = (ROOT / 'src/studio/topt/webserver/server/ServerHandler.java').read_text()

class Screenshots9EditorTests(unittest.TestCase):
    def test_txt_edit_mode_expands_the_modal_only_when_editing(self):
        enter = JS[JS.index('function enterEditMode('):JS.index('function exitEditMode(', JS.index('function enterEditMode('))]
        self.assertIn("classList.add('preview-large','text-edit-mode')", enter)
        self.assertIn('textarea.editor', CSS)
        self.assertIn('#previewModal.text-edit-mode .modal-content', CSS)
        self.assertIn('flex:1 1 auto', CSS)
        self.assertIn('min-height:0 !important', CSS)

    def test_exit_and_close_remove_expanded_editor_state(self):
        self.assertIn("classList.remove('text-edit-mode','preview-large')", JS)
        self.assertIn("'archive-list-mode','archive-entry-mode','text-edit-mode'", JS)

    def test_jar_is_treated_as_zip_compatible_archive(self):
        self.assertIn("zip:['zip','jar','rar','7z','tar','gz','bz2','xz']", JS)
        self.assertIn("isJar: archiveExt === 'jar'", JS)
        self.assertIn("kind === 'zip' || kind === 'apk' || kind === 'deb'", JS)
        # The server uses Java's ZIP readers/writers generically, without a .zip-only extension gate.
        self.assertIn('new ZipFile(realArchiveFile)', SERVER)
        self.assertIn('new ZipInputStream(new BufferedInputStream(in))', SERVER)
        self.assertIn('new ZipOutputStream(new BufferedOutputStream(out))', SERVER)

    def test_jar_manifest_and_signature_text_files_are_editable(self):
        text_types = JS[JS.index('text:['):JS.index('doc:[', JS.index('text:['))]
        self.assertIn("'mf'", text_types)
        self.assertIn("'sf'", text_types)
        self.assertIn('MAP.put("mf", "text/plain")', MIME)
        self.assertIn('MAP.put("sf", "text/plain")', MIME)
        self.assertIn('action=savearchivefile', JS)

    def test_jar_signature_warning_is_shown_when_writes_are_enabled(self):
        self.assertIn('JAR signature note:', JS)
        self.assertIn('editing a signed JAR', JS)
        self.assertIn('archiveState.isJar && archiveState.canWrite', JS)

if __name__ == '__main__':
    unittest.main(verbosity=2)
