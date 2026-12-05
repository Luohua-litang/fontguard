"""Modrinth publisher for FontGuard.

Reads the token from MODRINTH_TOKEN (never written to disk). Creates the project as a draft on the
first run and stores the resulting project id in publish/project-id.txt so later runs can resume.
"""
from __future__ import annotations

import argparse
import json
import mimetypes
import os
import sys
import time
import urllib.error
import urllib.request
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DIST = ROOT / "dist" / "multiversion"
DESCRIPTION = ROOT / "publish" / "description.md"
ICON = ROOT / "neoforge" / "src" / "main" / "resources" / "assets" / "fontguard" / "icon.png"
PROJECT_ID_FILE = ROOT / "publish" / "project-id.txt"
API = "https://api.modrinth.com/v2"
USER_AGENT = "fontguard-publisher/1.0 (Modrinth upload script)"

CHANGELOG = (
    "Initial release.\n\n"
    "- Blocks .ttf/.otf/.ttc/.otc from resource packs that are not explicitly trusted, so no font "
    "bytes reach FreeType.\n"
    "- Deny-by-default prompt with allow-once and always-trust options.\n"
    "- Trust fingerprints cover every font file in a pack.\n"
    "- Bundled CLI for offline scanning and trust management.\n\n"
    "Mitigates the minecraft2shell class of vulnerabilities (FreeType TrueType hinting "
    "out-of-bounds write). Not an official patch."
)


def call(method: str, path: str, token: str, payload: bytes | None = None, ctype: str | None = None):
    headers = {"Authorization": token, "User-Agent": USER_AGENT}
    if ctype:
        headers["Content-Type"] = ctype
    request = urllib.request.Request(API + path, data=payload, headers=headers, method=method)
    try:
        with urllib.request.urlopen(request, timeout=180) as response:
            raw = response.read()
            return response.status, json.loads(raw) if raw else None
    except urllib.error.HTTPError as error:
        detail = error.read().decode("utf-8", "replace")
        raise RuntimeError(f"{method} {path} -> HTTP {error.code}: {detail}")


def multipart(fields: list[tuple[str, str, bytes, str | None]], files: list[tuple[str, Path]]):
    boundary = "----fontguard" + uuid.uuid4().hex
    out = bytearray()
    for name, filename, data, ctype in fields:
        out += f"--{boundary}\r\n".encode()
        out += f'Content-Disposition: form-data; name="{name}"; filename="{filename}"\r\n'.encode()
        if ctype:
            out += f"Content-Type: {ctype}\r\n".encode()
        out += b"\r\n" + data + b"\r\n"
    for name, path in files:
        data = path.read_bytes()
        ctype = mimetypes.guess_type(path.name)[0] or "application/octet-stream"
        out += f"--{boundary}\r\n".encode()
        out += f'Content-Disposition: form-data; name="{name}"; filename="{path.name}"\r\n'.encode()
        out += f"Content-Type: {ctype}\r\n".encode()
        out += b"\r\n" + data + b"\r\n"
    out += f"--{boundary}--\r\n".encode()
    return bytes(out), f"multipart/form-data; boundary={boundary}"


def project_payload() -> dict:
    return {
        "slug": "fontguard-mc",
        "title": "FontGuard",
        "description": "Blocks untrusted resource-pack fonts before they reach FreeType (mitigates minecraft2shell RCE).",
        "body": DESCRIPTION.read_text(encoding="utf-8"),
        "categories": ["utility"],
        "project_type": "mod",
        "license_id": "MIT",
        "environment": "client_and_server",
        "client_side": "optional",
        "server_side": "optional",
        "is_draft": True,
        "initial_versions": [],
    }


def create_project(token: str) -> str:
    data = json.dumps(project_payload(), ensure_ascii=False).encode()
    payload, ctype = multipart([("data", "data.json", data, "application/json")], [("icon", ICON)])
    _, result = call("POST", "/project", token, payload, ctype)
    print(f"created draft project {result['id']}")
    PROJECT_ID_FILE.write_text(result["id"], encoding="utf-8")
    return result["id"]


def existing_versions(token: str, project_id: str) -> set[str]:
    try:
        _, versions = call("GET", f"/project/{project_id}/versions", token)
        return {version["version_number"] for version in versions}
    except RuntimeError:
        # The draft project is private; a token without read scopes cannot list it. Upload anyway.
        return set()


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--dry-run", action="store_true")
    parser.add_argument("--project-id")
    args = parser.parse_args()

    token = os.environ.get("MODRINTH_TOKEN")
    if not token:
        print("MODRINTH_TOKEN is not set", file=sys.stderr)
        return 2

    if args.dry_run:
        status, user = call("GET", "/user", token)
        print(f"token ok for {user['username']} (HTTP {status})")
        return 0

    project_id = args.project_id or (PROJECT_ID_FILE.read_text(encoding="utf-8").strip()
                                     if PROJECT_ID_FILE.is_file() else None)
    if not project_id:
        project_id = create_project(token)
    print(f"project: {project_id}")

    skip = existing_versions(token, project_id)
    failures: list[str] = []
    uploaded = 0
    for directory in sorted(DIST.iterdir(), key=lambda p: [int(x) for x in p.name.split(".")]):
        if not directory.is_dir():
            continue
        for jar in sorted(directory.glob("*.jar")):
            mc = directory.name
            loader = "fabric" if "fabric" in jar.name else "neoforge"
            version_number = f"1.0.0+{mc}-{loader}"
            if version_number in skip:
                print(f"skip {version_number} (already uploaded)")
                continue
            data = {
                "project_id": project_id,
                "name": f"FontGuard 1.0.0 ({mc}, {loader})",
                "version_number": version_number,
                "changelog": CHANGELOG,
                "game_versions": [mc],
                "loaders": [loader],
                "version_type": "release",
                "environment": "client_and_server",
                "featured": False,
                "dependencies": [],
                "file_parts": ["file"],
                "primary_file": "file",
            }
            body = json.dumps(data).encode()
            payload, ctype = multipart([("data", "data.json", body, "application/json")], [("file", jar)])
            try:
                _, result = call("POST", "/version", token, payload, ctype)
                uploaded += 1
                print(f"uploaded {version_number} -> {result['id']}")
            except RuntimeError as error:
                failures.append(f"{version_number}: {error}")
                print(f"FAILED {version_number}: {error}", file=sys.stderr)
            time.sleep(0.4)

    print(f"\nuploaded {uploaded}, skipped {len(skip & set()) if False else len(skip)}, failed {len(failures)}")
    for failure in failures:
        print(" - " + failure)
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
