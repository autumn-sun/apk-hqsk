import contextlib
import io
import json
from pathlib import Path
import shutil
import tempfile
import unittest
from unittest.mock import patch

import package


class PackagingTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        (self.root / "packaging").mkdir()
        shutil.copy2(Path(__file__).resolve().parents[1] / "packaging/companies.json",
                     self.root / "packaging/companies.json")
        self.root_patch = patch.object(package, "ROOT", self.root)
        self.root_patch.start()
        self.addCleanup(self.root_patch.stop)
        for business in ("recipe", "wallpaper"):
            directory = self.root / "businesses" / business
            (directory / "src/main/java").mkdir(parents=True)
            (directory / "business.json").write_text("{}")
        for index in range(10):
            directory = self.root / "apps" / f"app{index}"
            directory.mkdir(parents=True)
            config = {"type": "recipe" if index < 7 else "wallpaper",
                      "applicationId": f"com.example.app{index}",
                      "versionName": "1.0.0", "versionCode": 1, "businessAppId": 2000 + index}
            (directory / "app.json").write_text(json.dumps(config))

    def apk(self, key, name="1.0.0", code="1", variant="prodRelease"):
        config = json.loads((self.root / "apps" / key / "app.json").read_text())
        environment = "dev" if variant == "devDebug" else "prod"
        build_type = "release" if variant == "prodRelease" else "debug"
        path = self.root / "release" / key / f"{key}-{config['applicationId']}-{environment}-{build_type}-v{name}-{code}.apk"
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(f"APK {key} {name} {code} {variant}".encode())
        return path

    def build_success(self, args, log):
        if any(arg.startswith(":app:assemble") for arg in args):
            key = next(arg.split("=", 1)[1] for arg in args if arg.startswith("-PappKey="))
            name = next(arg.split("=", 1)[1] for arg in args if arg.startswith("-PappVersionName="))
            code = next(arg.split("=", 1)[1] for arg in args if arg.startswith("-PappVersionCode="))
            task = next(arg for arg in args if arg.startswith(":app:assemble"))
            variant = task[len(":app:assemble"):]
            self.apk(key, name, code, variant[0].lower() + variant[1:])
        return 0

    def test_ten_apps_are_selected_without_adding_variants(self):
        self.assertEqual(10, len(package.select_apps([], all_apps=True)))
        self.assertEqual(7, len(package.select_apps([], business_type="recipe")))
        self.assertEqual(3, len(package.select_apps([], business_type="wallpaper")))

    def test_bad_keys_and_missing_types_fail(self):
        for keys, business in [(["../escape"], None), (["missing"], None), ([], "unknown")]:
            with self.assertRaises(ValueError):
                package.select_apps(keys, business_type=business)

    def test_version_pair_and_safe_filename(self):
        config = {"versionName": "1.0.0", "versionCode": 1}
        self.assertEqual(("2.0.0", "20000"), package.version(config, "2.0.0", "20000"))
        self.assertEqual(("1.0.0", "1"), package.version(config))
        for name, code in [("2.0.0", None), ("../escape", "2"), ("2", "0"), ("2", "2100000001")]:
            with self.assertRaises(ValueError):
                package.version(config, name, code)

    def test_batch_override_reaches_every_target_without_editing_config(self):
        before = {p: p.read_bytes() for p in (self.root / "apps").glob("*/app.json")}
        with patch.object(package, "run", side_effect=self.build_success) as run, contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(0, package.main(["--type", "wallpaper", "--version-name", "2.0.0", "--version-code", "20000"]))
        self.assertEqual(6, run.call_count)
        for call in run.call_args_list:
            self.assertIn("-PappVersionName=2.0.0", call.args[0])
            self.assertIn("-PappVersionCode=20000", call.args[0])
        self.assertEqual(before, {p: p.read_bytes() for p in before})

    def test_preflight_failure_prevents_all_builds(self):
        with patch.object(package, "run", side_effect=[0, 1]) as run, contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(1, package.main(["--all"]))
        self.assertTrue(all(":app:validatePackaging" in call.args[0] for call in run.call_args_list))

    def test_keep_going_still_returns_failure(self):
        self.apk("app1")
        with patch.object(package, "run", side_effect=[0, 0, 1, 0]) as run, contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(io.StringIO()):
            self.assertEqual(1, package.main(["app0", "app1", "--keep-going"]))
        self.assertEqual(4, run.call_count)

    def test_dry_run_never_invokes_gradle(self):
        with patch.object(package, "run") as run, contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(0, package.main(["--all", "--dry-run"]))
        run.assert_not_called()

    def test_batch_replaces_old_version_once_and_preserves_per_app_files(self):
        old_apk = self.apk("app0", "0.9.0", "9")
        batch = self.root / "release/1.0.0"
        (batch / "未参加本批次的主体").mkdir(parents=True)
        (batch / "stale.apk").write_bytes(b"old batch")
        with patch.object(package, "run", side_effect=self.build_success), contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(0, package.main(["--all"]))
        company = batch / "上海誉拥网络科技有限公司"
        self.assertEqual(10, len(list(company.glob("*.apk"))))
        self.assertEqual([company], list(batch.iterdir()))
        self.assertEqual(b"APK app0 0.9.0 9 prodRelease", old_apk.read_bytes())
        for copied in company.glob("*.apk"):
            key = copied.name.split("-", 1)[0]
            source = self.root / "release" / key / copied.name
            self.assertEqual(source.read_bytes(), copied.read_bytes())

    def test_companies_use_business_id_and_only_successful_apps_create_directories(self):
        for key, app_id in [("app0", 6007), ("app1", 1000), ("app2", 5002)]:
            path = self.root / "apps" / key / "app.json"
            config = json.loads(path.read_text())
            config["businessAppId"] = app_id
            path.write_text(json.dumps(config))
        self.apk("app0"); self.apk("app1"); self.apk("app2")
        with patch.object(package, "run", side_effect=[0, 0, 0, 0, 1, 0]), contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(io.StringIO()):
            self.assertEqual(1, package.main(["app0", "app1", "app2", "--keep-going"]))
        batch = self.root / "release/1.0.0"
        self.assertEqual({"海南冠朝网络科技有限公司", "上饶市先汇网络科技有限公司"}, {p.name for p in batch.iterdir()})

    def test_mapping_includes_confirmed_ids_and_preserves_gaps(self):
        for app_id, company in [(1000, "上海曜誉网络科技有限公司"), (2009, "上海誉拥网络科技有限公司"),
                                (3016, "重庆简盛全网络科技有限公司"), (4005, "道驭网络科技（山西）有限公司"),
                                (5002, "上饶市先汇网络科技有限公司"), (6007, "海南冠朝网络科技有限公司")]:
            self.assertEqual({"app0": company}, package.company_assignments([("app0", {"businessAppId": app_id}, "1.0.0", "1")]))
        for gap in [3012, 3013, 4003, 4012]:
            with self.assertRaises(ValueError):
                package.company_assignments([("app0", {"businessAppId": gap}, "1.0.0", "1")])

    def test_different_versions_are_grouped_and_each_source_version_is_retained(self):
        path = self.root / "apps/app1/app.json"
        config = json.loads(path.read_text()); config.update(versionName="2.0.0", versionCode=2)
        path.write_text(json.dumps(config))
        with patch.object(package, "run", side_effect=self.build_success), contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(0, package.main(["app0", "app1"]))
        for name, key in [("1.0.0", "app0"), ("2.0.0", "app1")]:
            files = list((self.root / "release" / name).rglob("*.apk"))
            self.assertEqual(1, len(files)); self.assertTrue(files[0].name.startswith(key + "-"))

    def test_preflight_failure_and_dry_run_preserve_previous_batch(self):
        batch = self.root / "release/1.0.0"
        batch.mkdir(parents=True); old = batch / "old.apk"; old.write_bytes(b"previous")
        with patch.object(package, "run", side_effect=[0, 1]), contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(1, package.main(["--all"]))
        self.assertEqual(b"previous", old.read_bytes())
        with patch.object(package, "run") as run, contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(0, package.main(["--all", "--dry-run"]))
        run.assert_not_called(); self.assertEqual(b"previous", old.read_bytes())

    def test_single_explicit_app_does_not_clear_or_create_batch_archives(self):
        batch = self.root / "release/1.0.0"
        batch.mkdir(parents=True); old = batch / "old.apk"; old.write_bytes(b"previous")
        with patch.object(package, "run", side_effect=self.build_success), contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(0, package.main(["app0"]))
        self.assertEqual([old], list(batch.iterdir()))

    def test_missing_export_is_failure_and_never_copies_other_version(self):
        old_apk = self.apk("app0", "0.9.0", "9")
        with patch.object(package, "run", return_value=0), contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(io.StringIO()):
            self.assertEqual(1, package.main(["app0", "app1"]))
        self.assertTrue(old_apk.exists())
        self.assertFalse((self.root / "release/1.0.0").exists())

    def test_reserved_and_symlink_directories_are_never_deleted(self):
        for name in ["app0", "APP0", "logs"]:
            with self.subTest(name=name), self.assertRaises(ValueError):
                package.batch_directories([("app0", {}, name, "1")])
        outside = self.root / "keep"; outside.mkdir()
        protected = outside / "file"; protected.write_bytes(b"keep")
        release = self.root / "release"; release.mkdir()
        (release / "1.0.0").symlink_to(outside, target_is_directory=True)
        with self.assertRaises(ValueError):
            package.batch_directories([("app0", {}, "1.0.0", "1")])
        self.assertEqual(b"keep", protected.read_bytes())

    def test_unknown_company_is_rejected_before_gradle_or_deleting_archive(self):
        path = self.root / "apps/app0/app.json"
        config = json.loads(path.read_text()); config["businessAppId"] = 9999
        path.write_text(json.dumps(config))
        with patch.object(package, "run") as run, contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(io.StringIO()), self.assertRaises(SystemExit):
            package.main(["--all"])
        run.assert_not_called()

    def test_copy_failure_removes_partial_file_and_empty_company_directory(self):
        source = self.apk("app0")
        target = self.root / "release/1.0.0/上海誉拥网络科技有限公司"
        with patch.object(package.shutil, "copy2", side_effect=OSError("disk full")), self.assertRaises(OSError):
            package.copy_batch_apk(source, target)
        self.assertFalse(target.exists()); self.assertTrue(source.exists())


if __name__ == "__main__":
    unittest.main()
