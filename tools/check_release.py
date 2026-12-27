#!/usr/bin/env python3
"""Checks a published GitHub release against what Legato's in-app updater expects.

    python3 tools/check_release.py v1.0.7
    python3 tools/check_release.py v1.0.7 --apk-dir path/to/built/apks
    python3 tools/check_release.py --api-json base/app/src/test/resources/github-release-v1.0.7.json

Without --api-json the release is read with `gh api repos/<repo>/releases/tags/<tag>`, the same
GitHub REST API the updater calls. The check verifies:
  - the tag is strict semver (vX.Y.Z or vX.Y.Z-beta.N);
  - a stable release is not a pre-release (and a beta is);
  - all four APK names exist: Legato-<version>-ARMv8.apk, -ARMv7.apk, -universal.apk, -TV.apk
    (betas: Legato-Beta-<version>-...);
  - every APK has a GitHub sha256:<64 hex> digest matching its download URL;
  - with --apk-dir, the local files' SHA-256 values match those digests (what AppUpdater checks).

The updater picks ARMv8 for 64-bit phones, ARMv7 for 32-bit phones, and ignores Myspoti 2.x releases.
Exits 1 with a list of problems when the release does not fit.
"""
import argparse
import hashlib
import json
import re
import subprocess
import sys
from pathlib import Path

TAG = re.compile(r"^v(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)(?:-beta\.([1-9]\d*))?$")
DIGEST = re.compile(r"^sha256:[0-9a-f]{64}$")
SUFFIXES = ("ARMv8", "ARMv7", "universal", "TV")


def expected_assets(tag):
    """(names, is_beta, version) for a strict release tag, or None for another tag."""
    m = TAG.match(tag)
    if not m:
        return None
    version = tag[1:]
    beta = m.group(4) is not None
    base = f"Legato-Beta-{version}" if beta else f"Legato-{version}"
    return [f"{base}-{suffix}.apk" for suffix in SUFFIXES], beta, version


def sha256_of(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def validate(release, repo="zhatex/Myspot", tag=None, apk_dir=None):
    """Returns a list of human-readable problems (empty when the release is good)."""
    if not isinstance(release, dict):
        return ["release payload is not a JSON object"]
    problems = []
    actual_tag = release.get("tag_name", "")
    tag = tag or actual_tag
    if actual_tag != tag:
        problems.append(f"payload tag_name {actual_tag!r} does not match {tag!r}")
    exp = expected_assets(tag)
    if exp is None:
        return problems + [f"{tag!r} is not vX.Y.Z or vX.Y.Z-beta.N (strict semver, N from 1)"]
    names, beta, _version = exp
    if release.get("draft") is not False:
        problems.append("the release is still a draft")
    if bool(release.get("prerelease")) != beta:
        problems.append(f"prerelease={release.get('prerelease')!r} does not match tag {tag}")
    want_html = f"https://github.com/{repo}/releases/tag/{tag}"
    if release.get("html_url") != want_html:
        problems.append(f"html_url is {release.get('html_url')!r}, expected {want_html!r}")
    assets = {
        a.get("name"): a
        for a in release.get("assets", [])
        if isinstance(a, dict)
    }
    for name in names:
        asset = assets.get(name)
        if asset is None:
            problems.append(f"missing APK asset {name}")
            continue
        want_url = f"https://github.com/{repo}/releases/download/{tag}/{name}"
        if asset.get("browser_download_url") != want_url:
            problems.append(f"{name}: browser_download_url is {asset.get('browser_download_url')!r}, expected {want_url!r}")
        digest = asset.get("digest") or ""
        if not DIGEST.match(digest):
            problems.append(f"{name}: GitHub digest missing or not sha256:<64 hex>: {digest!r}")
        size = asset.get("size")
        if not isinstance(size, int) or size <= 0:
            problems.append(f"{name}: asset size missing or zero")
        if apk_dir:
            path = Path(apk_dir) / name
            if not path.is_file():
                problems.append(f"{name}: not found in {apk_dir}")
            elif DIGEST.match(digest):
                actual = sha256_of(path)
                want = digest.split(":", 1)[1]
                if actual != want:
                    problems.append(f"{name}: local SHA-256 {actual} does not match release digest {digest}")
    return problems


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("tag", nargs="?", help="release tag, e.g. v1.0.7")
    parser.add_argument("--repo", default="zhatex/Myspot", help="GitHub repository (default: zhatex/Myspot)")
    parser.add_argument("--api-json", help="read the GitHub REST API release object from this file instead of gh")
    parser.add_argument("--apk-dir", help="directory with the locally built APKs; their SHA-256 is compared")
    args = parser.parse_args()

    if args.api_json:
        text = Path(args.api_json).read_text(encoding="utf-8")
        release = json.loads(text)
        if not isinstance(release, dict):
            sys.exit("::error::--api-json must contain one release object")
    else:
        if not args.tag:
            parser.error("give a tag or --api-json")
        result = subprocess.run(
            ["gh", "api", f"repos/{args.repo}/releases/tags/{args.tag}"],
            capture_output=True, text=True,
        )
        if result.returncode != 0:
            sys.exit(f"::error::could not read release {args.tag} from {args.repo}: {result.stderr.strip()}")
        release = json.loads(result.stdout)

    tag = args.tag or release.get("tag_name", "")
    problems = validate(release, repo=args.repo, tag=tag, apk_dir=args.apk_dir)
    if problems:
        for problem in problems:
            print(f"::error::{problem}")
        sys.exit(1)

    names, _beta, version = expected_assets(tag)
    assets = {a["name"]: a for a in release.get("assets", []) if isinstance(a, dict)}
    print(f"{tag} is a valid published release for the updater (version {version}):")
    for name in names:
        asset = assets[name]
        print(f"  {name}  {asset['digest']}  {asset['browser_download_url']}")
    print("  arm64-v8a phones -> ARMv8.apk, armeabi-v7a phones -> ARMv7.apk")
    if args.apk_dir:
        print(f"  local APKs in {args.apk_dir} match every SHA-256 digest")


if __name__ == "__main__":
    main()
