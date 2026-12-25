#!/usr/bin/env python3
"""Downloads a version of the game with Fabric for scripts/gametest.py, for all the launcher does not have.

    python scripts/launcher.py 1.20.1 26.1.2
    MODRINTH_META=run/launcher python scripts/gametest.py --version 1.20.1-0.19.5

The folders look like those of the Modrinth App. What the app already has is copied from there, every file is checked.
"""
import argparse
import hashlib
import json
import os
import shutil
import sys
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from gametest import ROOT, allowed, path_of

APP = Path(os.environ.get("APPDATA", "~")).expanduser() / "ModrinthApp" / "meta"
VERSIONS = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
PROFILE = "https://meta.fabricmc.net/v2/versions/loader/{}/{}/profile/json"
ASSETS = "https://resources.download.minecraft.net/"


def fetch(url):
    request = urllib.request.Request(url, headers={"User-Agent": "java-http-client"})
    with urllib.request.urlopen(request, timeout=60) as answer:
        return answer.read()


def place(target, path, url, sha1=None):
    """@return how many bytes had to be downloaded"""
    file = target / path
    for known in (file, APP / path):
        if known.exists() and (sha1 is None or hashlib.sha1(known.read_bytes()).hexdigest() == sha1):
            if known != file:
                file.parent.mkdir(parents=True, exist_ok=True)
                shutil.copy2(known, file)
            return 0
    for attempt in range(3):
        try:
            data = fetch(url)
            break
        except OSError:
            if attempt == 2:
                raise
    if sha1 and hashlib.sha1(data).hexdigest() != sha1:
        raise ValueError(f"{url} is not the file it should be")
    file.parent.mkdir(parents=True, exist_ok=True)
    part = file.with_name(file.name + ".part")
    part.write_bytes(data)
    part.replace(file)
    return len(data)


def install(minecraft, loader, target):
    found = next((entry for entry in json.loads(fetch(VERSIONS))["versions"] if entry["id"] == minecraft), None)
    if not found:
        sys.exit(f"There is no Minecraft {minecraft}")
    version = json.loads(fetch(found["url"]))
    fabric = json.loads(fetch(PROFILE.format(minecraft, loader)))
    # Fabric brings its own version of some libraries, two of the same do not work
    own = {entry["name"].rsplit(":", 1)[0] for entry in fabric["libraries"]}
    version["libraries"] = fabric["libraries"] + [entry for entry in version["libraries"] if entry["name"].rsplit(":", 1)[0] not in own]
    version["mainClass"] = fabric["mainClass"]
    name = f"{minecraft}-{loader}"
    version["id"] = name

    jobs = [(f"versions/{name}/{name}.jar", version["downloads"]["client"]["url"], version["downloads"]["client"]["sha1"])]
    for entry in filter(allowed, version["libraries"]):
        file = entry.get("downloads", {}).get("artifact", {})
        path = path_of(entry)
        jobs.append((f"libraries/{path}", file.get("url") or entry["url"] + path, file.get("sha1") or entry.get("sha1")))
    index = version["assetIndex"]
    place(target, f"assets/indexes/{index['id']}.json", index["url"], index["sha1"])
    objects = json.loads((target / "assets" / "indexes" / f"{index['id']}.json").read_text(encoding="utf-8"))["objects"]
    for sha1 in {entry["hash"] for entry in objects.values()}:
        jobs.append((f"assets/objects/{sha1[:2]}/{sha1}", f"{ASSETS}{sha1[:2]}/{sha1}", sha1))
    with ThreadPoolExecutor(8) as pool:
        loaded = sum(pool.map(lambda job: place(target, *job), jobs))
    # last, so that a version with this file is complete
    (target / "versions" / name / f"{name}.json").write_text(json.dumps(version), encoding="utf-8")
    print(f"{name}: {len(jobs)} files, {loaded / 1e6:.0f} MB downloaded")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("versions", nargs="+", help="like 1.20.1")
    parser.add_argument("--loader", default="0.19.5")
    parser.add_argument("--dir", type=Path, default=ROOT / "run" / "launcher")
    args = parser.parse_args()
    for minecraft in args.versions:
        install(minecraft, args.loader, args.dir)


if __name__ == "__main__":
    main()
