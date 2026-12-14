#!/usr/bin/env python3
"""Select apps by key or business type and build them sequentially."""
import argparse
import json
from pathlib import Path
import re
import shlex
import shutil
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[1]
KEY = re.compile(r"[a-z][a-z0-9_-]*\Z")
VERSION = re.compile(r"[A-Za-z0-9][A-Za-z0-9._+\-]{0,63}\Z")
VARIANTS = ("devDebug", "prodDebug", "prodRelease")


def read_json(path):
    try:
        value = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError) as error:
        raise ValueError(f"Cannot read {path.relative_to(ROOT)}: {error}") from error
    if not isinstance(value, dict):
        raise ValueError(f"{path}: expected a JSON object")
    return value


def version(config, name=None, code=None):
    if (name is None) != (code is None):
        raise ValueError("--version-name and --version-code must be supplied together")
    name = name if name is not None else str(config.get("versionName", ""))
    code = code if code is not None else str(config.get("versionCode", ""))
    if not VERSION.fullmatch(name):
        raise ValueError("Invalid version name; use 1-64 filename-safe characters")
    if not re.fullmatch(r"[1-9][0-9]{0,9}", code) or int(code) > 2100000000:
        raise ValueError("Version code must be an integer from 1 to 2100000000")
    return name, code


def select_apps(keys, all_apps=False, business_type=None):
    if keys and (all_apps or business_type):
        raise ValueError("Choose app keys, --all, or --type; do not combine them")
    if business_type and not KEY.fullmatch(business_type):
        raise ValueError("Invalid business type")
    if keys:
        selected = list(dict.fromkeys(keys))
    else:
        selected = sorted(path.parent.name for path in (ROOT / "apps").glob("*/app.json"))
    apps = []
    for key in selected:
        if not KEY.fullmatch(key):
            raise ValueError(f"Invalid app key: {key}")
        config = read_json(ROOT / "apps" / key / "app.json")
        if business_type and config.get("type") != business_type:
            continue
        apps.append((key, config))
    if not apps:
        raise ValueError("No matching apps")
    return apps


def command(key, task, name=None, code=None, offline=False):
    args = [str(ROOT / "gradlew"), f":app:{task}", f"-PappKey={key}"]
    if name is not None:
        args.extend([f"-PappVersionName={name}", f"-PappVersionCode={code}"])
    args.append("--console=plain")
    if offline:
        args.append("--offline")
    return args


def run(args, log):
    with log.open("w", encoding="utf-8") as output:
        result = subprocess.run(args, cwd=ROOT, stdout=output, stderr=subprocess.STDOUT)
    if result.returncode:
        print(f"FAILED: see {log}", file=sys.stderr)
        print("\n".join(log.read_text(encoding="utf-8", errors="replace").splitlines()[-35:]), file=sys.stderr)
    return result.returncode


def company_assignments(plan):
    companies = read_json(ROOT / "packaging/companies.json")
    owners = {}
    for company, ids in companies.items():
        if not company.strip() or company in (".", "..") or any(c in company for c in "/\\\0"):
            raise ValueError(f"Invalid company directory name: {company!r}")
        if not isinstance(ids, list):
            raise ValueError(f"{company}: expected a list of business app IDs")
        for app_id in ids:
            if type(app_id) is not int or app_id <= 0 or app_id in owners:
                raise ValueError(f"Invalid or duplicate company app ID: {app_id!r}")
            owners[app_id] = company
    assignments = {}
    for key, config, _, _ in plan:
        value = str(config.get("businessAppId", ""))
        if not re.fullmatch(r"[1-9][0-9]*", value) or int(value) not in owners:
            raise ValueError(f"{key}: businessAppId={value!r} has no company mapping; update packaging/companies.json")
        assignments[key] = owners[int(value)]
    return assignments


def batch_directories(plan):
    release = ROOT / "release"
    if release.is_symlink():
        raise ValueError("Refusing to clear batch archives through a symlinked release directory")
    # A version like 'jsj' or 'logs' must never erase an app archive or build logs.
    reserved = {p.parent.name.casefold() for p in (ROOT / "apps").glob("*/app.json")} | {"logs"}
    directories = {}
    for _, _, name, _ in plan:
        if not VERSION.fullmatch(name) or name.casefold() in reserved:
            raise ValueError(f"Version name {name!r} conflicts with a reserved release directory")
        path = release / name
        if path.is_symlink() or (path.exists() and not path.is_dir()):
            raise ValueError(f"Batch archive must be a regular directory: {path}")
        directories[name] = path
    return directories


def exported_apk(key, config, name, code, variant):
    environment = "dev" if variant == "devDebug" else "prod"
    build_type = "release" if variant == "prodRelease" else "debug"
    filename = f"{key}-{config['applicationId']}-{environment}-{build_type}-v{name}-{code}.apk"
    return ROOT / "release" / key / filename


def copy_batch_apk(source, directory):
    if not source.is_file():
        raise OSError(f"Expected APK was not exported: {source}")
    directory.mkdir(parents=True, exist_ok=True)
    temporary = None
    try:
        with tempfile.NamedTemporaryFile(dir=directory, prefix=".copy-", suffix=".tmp", delete=False) as output:
            temporary = Path(output.name)
        shutil.copy2(source, temporary)
        destination = directory / source.name
        temporary.replace(destination)
        return destination
    finally:
        if temporary is not None:
            temporary.unlink(missing_ok=True)
        if not any(directory.iterdir()):
            directory.rmdir()


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apps", nargs="*", help="Application keys under apps/")
    selection = parser.add_mutually_exclusive_group()
    selection.add_argument("--all", action="store_true", help="Build every configured app")
    selection.add_argument("--type", help="Build only apps of this business type")
    parser.add_argument("--list", action="store_true", help="List apps without building")
    parser.add_argument("--variant", choices=VARIANTS, default="prodRelease")
    parser.add_argument("--version-name", help="Override the displayed version for all selected apps")
    parser.add_argument("--version-code", help="Override the internal version for all selected apps")
    parser.add_argument("--dry-run", action="store_true", help="Print plan and commands without invoking Gradle")
    parser.add_argument("--offline", action="store_true", help="Use only cached Gradle dependencies")
    parser.add_argument("--keep-going", action="store_true", help="Continue with other apps after a build fails")
    options = parser.parse_args(argv)
    if not (options.apps or options.all or options.type or options.list):
        parser.error("Choose app keys, --all, --type, or --list")
    try:
        apps = select_apps(options.apps, options.all, options.type)
        packages = set()
        plan = []
        for key, config in apps:
            business_type = config.get("type", "")
            if not isinstance(business_type, str) or not KEY.fullmatch(business_type):
                raise ValueError(f"{key}: invalid business type")
            business = ROOT / "businesses" / business_type
            if not (business / "business.json").is_file() or not (business / "src/main/java").is_dir():
                raise ValueError(f"{key}: business '{business_type}' is not implemented")
            package = config.get("applicationId", "")
            if not isinstance(package, str) or not re.fullmatch(r"[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+", package):
                raise ValueError(f"{key}: invalid applicationId")
            if package in packages:
                raise ValueError(f"Duplicate applicationId in selected apps: {package}")
            packages.add(package)
            name, code = version(config, options.version_name, options.version_code)
            plan.append((key, config, name, code))
    except ValueError as error:
        parser.error(str(error))
    for key, config, name, code in plan:
        print(f"{key}: type={config['type']}, package={config['applicationId']}, version={name} ({code}), variant={options.variant}", flush=True)
    if options.list:
        return 0
    batch = options.all or options.type is not None or len(plan) > 1
    try:
        companies = company_assignments(plan) if batch else {}
        archives = batch_directories(plan) if batch else {}
    except ValueError as error:
        parser.error(str(error))
    task = "assemble" + options.variant[0].upper() + options.variant[1:]
    if options.dry_run:
        for directory in archives.values():
            print(f"Batch archive (clear existing directory after all preflights pass): {directory}")
        for key, config, name, code in plan:
            for selected_task in ("validatePackaging", task):
                print(shlex.join(command(key, selected_task, name, code, options.offline)))
            if batch:
                print(f"Copy: {exported_apk(key, config, name, code, options.variant)} -> {archives[name] / companies[key]}")
        return 0
    logs = ROOT / "release/logs"
    logs.mkdir(parents=True, exist_ok=True)
    # Preflight every target before spending time building any APK.
    for key, _, name, code in plan:
        log = logs / f"{key}-{options.variant}-v{name}-{code}-validate.log"
        if run(command(key, "validatePackaging", name, code, options.offline), log):
            return 1
    # Clear each display version once per batch, never once per application.
    try:
        for directory in archives.values():
            if directory.exists():
                shutil.rmtree(directory)
    except OSError as error:
        print(f"Cannot reset batch archive: {error}", file=sys.stderr)
        return 1
    failed = []
    for key, config, name, code in plan:
        print(f"Building {key}…", flush=True)
        log = logs / f"{key}-{options.variant}-v{name}-{code}-build.log"
        if run(command(key, task, name, code, options.offline), log):
            failed.append(key)
            if not options.keep_going:
                break
        else:
            print(f"OK: {ROOT / 'release' / key}", flush=True)
            if batch:
                try:
                    destination = copy_batch_apk(exported_apk(key, config, name, code, options.variant),
                                                 archives[name] / companies[key])
                    print(f"Copied: {destination}", flush=True)
                except OSError as error:
                    print(f"Archive failed for {key}: {error}", file=sys.stderr)
                    failed.append(key)
                    if not options.keep_going:
                        break
    if failed:
        print("Failed apps: " + ", ".join(failed), file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except KeyboardInterrupt:
        sys.exit(130)
