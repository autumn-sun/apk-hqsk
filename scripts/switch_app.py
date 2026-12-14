#!/usr/bin/env python3
"""Choose the application Android Studio will use after the next Gradle Sync."""
import argparse
from pathlib import Path
import re
import sys

from package import KEY, read_json, select_apps

ROOT = Path(__file__).resolve().parents[1]
APP_KEY_LINE = re.compile(r"^\s*appKey(?:\s*[=:]\s*|\s+|$)(.*?)\s*$")


def current_app(text):
    selected = "jsj"
    for line in text.splitlines():
        match = APP_KEY_LINE.fullmatch(line)
        if match:
            selected = match.group(1)
    return selected


def save_selection(path, text, key):
    # Preserve other local properties and comments, replacing any duplicate appKey entries.
    lines = text.splitlines(keepends=True)
    newline = "\r\n" if "\r\n" in text else "\n"
    result = []
    replaced = False
    for line in lines:
        if APP_KEY_LINE.fullmatch(line.rstrip("\r\n")):
            if not replaced:
                result.append(f"appKey={key}{newline}")
                replaced = True
        else:
            result.append(line)
    if not replaced:
        if result and not result[-1].endswith(("\n", "\r")):
            result[-1] += newline
        result.append(f"appKey={key}{newline}")
    path.write_bytes("".join(result).encode("utf-8"))


def main(argv=None):
    parser = argparse.ArgumentParser(description="选择 Android Studio 本地运行的应用；切换后需执行 Gradle Sync。")
    parser.add_argument("app", nargs="?", help="应用标识，例如 jsj；不传则显示交互菜单")
    parser.add_argument("--list", action="store_true", help="查看应用列表和当前本地选择，不修改配置")
    options = parser.parse_args(argv)
    if options.list and options.app:
        parser.error("--list 不与应用标识一起使用")
    try:
        # Validate direct keys before opening any path outside the application catalog.
        if options.app and not KEY.fullmatch(options.app):
            raise ValueError(f"无效应用标识：{options.app}")
        apps = select_apps([], all_apps=True)
        catalog = dict(apps)
        local = ROOT / "packaging.local.properties"
        text = local.read_bytes().decode("utf-8") if local.exists() else ""
        current = current_app(text)
        current_name = catalog.get(current, {}).get("appName", "未找到配置")
        print(f"当前本地应用：{current_name}（{current}）")
        if options.app:
            key = options.app
        else:
            for index, (key, config) in enumerate(apps, 1):
                marker = " ← 当前" if key == current else ""
                print(f"{index}. {config.get('appName', key)}（{key}，{config.get('type', '未设置类型')}）{marker}")
            if options.list:
                return 0
            while True:
                try:
                    answer = input("请选择序号（回车或 q 取消）：").strip()
                except EOFError:
                    answer = "q"
                if not answer or answer.lower() == "q":
                    print("已取消，未修改本地选择。")
                    return 0
                if answer.isascii() and answer.isdecimal() and 1 <= int(answer) <= len(apps):
                    key = apps[int(answer) - 1][0]
                    break
                print(f"请输入 1–{len(apps)} 之间的序号，或 q 取消。")
        if key not in catalog:
            raise ValueError(f"未找到应用 {key}；请先创建 apps/{key}/app.json，可用 --list 查看应用列表")
        config = catalog[key]
        business_type = config.get("type", "")
        if not isinstance(business_type, str) or not KEY.fullmatch(business_type):
            raise ValueError(f"{key} 的业务类型配置无效")
        business = ROOT / "businesses" / business_type
        read_json(business / "business.json")
        if not (business / "src/main/java").is_dir():
            raise ValueError(f"业务类型 {business_type} 尚未实现")
        save_selection(local, text, key)
        print(f"已选择：{config.get('appName', key)}（{key}）")
        print("请在 Android Studio 执行 Sync Project with Gradle Files，然后点击 Run。")
        print("Build Variants 继续用于选择环境；命令行 -PappKey 会覆盖此本地选择。")
        return 0
    except (ValueError, OSError) as error:
        parser.error(str(error))


if __name__ == "__main__":
    try:
        sys.exit(main())
    except KeyboardInterrupt:
        print("\n已取消切换。", file=sys.stderr)
        sys.exit(130)
