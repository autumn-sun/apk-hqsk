import contextlib
import io
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import package
import switch_app


class SwitchAppTest(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name)
        for module in (package, switch_app):
            root_patch = patch.object(module, "ROOT", self.root)
            root_patch.start()
            self.addCleanup(root_patch.stop)
        self.local = self.root / "packaging.local.properties"
        business = self.root / "businesses/recipe"
        (business / "src/main/java").mkdir(parents=True)
        (business / "business.json").write_text("{}")
        self.add_app("jsj", "简食记")

    def add_app(self, key, name):
        folder = self.root / "apps" / key
        folder.mkdir(parents=True)
        (folder / "app.json").write_text(json.dumps({"type": "recipe", "appName": name}), encoding="utf-8")

    def invoke(self, args, answers=()):
        output = io.StringIO()
        with patch("builtins.input", side_effect=answers), contextlib.redirect_stdout(output):
            result = switch_app.main(args)
        return result, output.getvalue()

    def test_direct_selection_creates_local_file_and_sync_reminder(self):
        result, output = self.invoke(["jsj"])
        self.assertEqual(0, result)
        self.assertEqual("appKey=jsj\n", self.local.read_text())
        self.assertIn("Sync Project with Gradle Files", output)

    def test_new_application_automatically_appears_and_can_be_selected(self):
        self.add_app("hqsk", "环球食客")
        _, output = self.invoke([], ["1"])
        self.assertIn("1. 环球食客（hqsk", output)
        self.assertEqual("appKey=hqsk\n", self.local.read_text())

    def test_replaces_duplicates_without_losing_other_properties_or_crlf(self):
        self.local.write_bytes(b"# local settings\r\nappKey : jsj\r\nother=value\r\nappKey=old")
        self.invoke(["jsj"])
        self.assertEqual(b"# local settings\r\nappKey=jsj\r\nother=value\r\n", self.local.read_bytes())

    def test_list_and_cancel_do_not_create_or_modify_selection(self):
        self.invoke(["--list"])
        self.assertFalse(self.local.exists())
        self.invoke([], [""])
        self.assertFalse(self.local.exists())
        self.local.write_text("# keep\nappKey=jsj\n")
        before = self.local.read_bytes()
        self.invoke([], ["q"])
        self.assertEqual(before, self.local.read_bytes())

    def test_invalid_menu_input_can_be_corrected(self):
        _, output = self.invoke([], ["0", "wrong", "2", "1"])
        self.assertIn("请输入 1–1 之间的序号", output)
        self.assertEqual("jsj", switch_app.current_app(self.local.read_text()))

    def test_invalid_key_or_unimplemented_business_never_overwrites_selection(self):
        self.local.write_text("appKey=jsj\n")
        before = self.local.read_bytes()
        self.add_app("missing-business", "未实现业务")
        config = self.root / "apps/missing-business/app.json"
        config.write_text(json.dumps({"type": "wallpaper"}))
        for key in ("../escape", "unknown", "missing-business"):
            with self.subTest(key=key), contextlib.redirect_stderr(io.StringIO()), self.assertRaises(SystemExit):
                self.invoke([key])
            self.assertEqual(before, self.local.read_bytes())

    def test_eof_cancels_and_unterminated_comments_are_preserved(self):
        with patch("builtins.input", side_effect=EOFError), contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(0, switch_app.main([]))
        self.assertFalse(self.local.exists())
        self.local.write_text("# keep this comment")
        self.invoke(["jsj"])
        self.assertEqual("# keep this comment\nappKey=jsj\n", self.local.read_text())


if __name__ == "__main__":
    unittest.main()
