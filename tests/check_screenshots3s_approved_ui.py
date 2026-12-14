import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JS = (ROOT / "res/raw/web_ui_script.js").read_text()
CSS = (ROOT / "src/studio/topt/webserver/web/WebUiCss.java").read_text()


class Screenshots3sApprovedUiTests(unittest.TestCase):
    def test_unlock_dialog_keeps_only_the_credential_instruction(self):
        self.assertIn("Enter the username and password configured in the WebServer app.'", JS)
        self.assertNotIn(
            "Browsing and reading stay available while locked; only protected changes require unlocking.",
            JS,
        )

    def test_deb_compression_explanation_is_filtered_but_package_entries_remain(self):
        self.assertIn("visibleDebNotices = archiveState.notices.filter", JS)
        self.assertIn("uses a compression format that this build can list and download but cannot expand internally", JS)
        self.assertIn("archiveRenderRows", JS)
        self.assertIn("archiveState.entries", JS)

    def test_mobile_toolbar_has_compact_responsive_grid(self):
        self.assertIn("@media(max-width:640px)", CSS)
        self.assertIn("grid-template-areas:'menu new controls' 'search search search'", CSS)
        self.assertIn("@media(max-width:380px)", CSS)
        self.assertIn("'controls controls controls' 'search search search'", CSS)

    def test_mobile_file_icons_are_smaller_without_global_desktop_override(self):
        self.assertIn(".grid-view .item-card .preview-area{height:88px;}", CSS)
        self.assertIn(".grid-view .item-card .preview-area svg{width:34px;height:34px;}", CSS)
        self.assertIn(".list-view .item-card .item-info .icon{width:1.25rem;height:1.25rem;}", CSS)

    def test_unlock_dialog_actions_have_more_space_below_password(self):
        self.assertIn(".auth-modal-content>.mt-5{margin-top:1.5rem;padding-top:.1rem;}", CSS)
        self.assertIn(".auth-modal-content{padding-bottom:1.25rem;}", CSS)


if __name__ == "__main__":
    unittest.main(verbosity=2)
