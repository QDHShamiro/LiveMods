#!/usr/bin/env python3
"""Tries popular mods from Modrinth with LiveMods: turning them off and on, and adding them to the running game.

    python scripts/compat.py fetch --count 100
    python scripts/compat.py run
    python scripts/compat.py table > docs/compat-1.21.11.md

It can be stopped at any time and goes on where it was. All of it is in run/compat, the launcher only lends the game.
With --part 3/20 a computer only does its share, the table reads the results of all parts from folders in run/compat.
"""
import argparse
import hashlib
import http.client
import json
import re
import shutil
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
HERE = ROOT / "run" / "compat"
MODS = HERE / "mods"
INDEX = HERE / "index.json"
API = "https://api.modrinth.com/v2/"
FABRIC_API = "P7dR8mSH"


def ask(path, **query):
    url = API + path + "?" + urllib.parse.urlencode({key: json.dumps(value) if isinstance(value, list) else value for key, value in query.items()})
    return json.loads(load(url))


def load(url):
    request = urllib.request.Request(url, headers={"User-Agent": "java-http-client"})
    for wait in (2, 10, 30, None):
        try:
            with urllib.request.urlopen(request, timeout=60) as answer:
                return answer.read()
        except (OSError, http.client.HTTPException) as problem:
            refused = isinstance(problem, urllib.error.HTTPError) and problem.code != 429 and problem.code < 500
            if refused or wait is None:
                raise
            time.sleep(wait)


def read(path, empty):
    return json.loads(path.read_text(encoding="utf-8")) if path.exists() else empty


def read_all(name):
    """What all parts have found, put together."""
    return {key: value for path in sorted(HERE.rglob(name)) for key, value in read(path, {}).items()}


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    part = path.with_name(path.name + ".part")
    part.write_text(json.dumps(value, indent=1), encoding="utf-8")
    part.replace(path)


def fetch(minecraft, count, part):
    """Fills the index: project id -> title, mod id, version, jar and the projects it needs."""
    share, parts = map(int, part.split("/"))
    index = read(INDEX, {})
    facets = [["project_type:mod"], ["categories:fabric"], [f"versions:{minecraft}"], ["client_side:required", "client_side:optional"]]
    wanted = [hit["project_id"] for offset in range(0, count, 100)
              for hit in ask("search", facets=facets, index="downloads", limit=min(100, count - offset), offset=offset)["hits"]][share - 1::parts]
    todo = [(project, True) for project in wanted]
    # it may have been stopped between a mod and what that needs
    todo += [(need, False) for entry in index.values() for need in entry["needs"]]
    while todo:
        project, popular = todo.pop(0)
        if project == FABRIC_API or project in index:
            if popular and project in index:
                index[project]["popular"] = True
            continue
        versions = ask(f"project/{project}/version", loaders=["fabric"], game_versions=[minecraft])
        if not versions:
            print("nothing for this version:", project)
            continue
        version = next((entry for entry in versions if entry["version_type"] == "release"), versions[0])
        file = next((entry for entry in version["files"] if entry["primary"]), version["files"][0])
        about = ask(f"project/{project}")
        jar = MODS / re.sub(r"[^\w.-]", "_", f"{about['slug']}-{version['version_number']}.jar")
        if not jar.exists():
            data = load(file["url"])
            if hashlib.sha512(data).hexdigest() != file["hashes"]["sha512"]:
                sys.exit(f"{file['url']} is not the file it should be")
            jar.parent.mkdir(parents=True, exist_ok=True)
            jar.write_bytes(data)
        needs = [entry["project_id"] for entry in version["dependencies"] if entry["dependency_type"] == "required" and entry["project_id"]]
        with zipfile.ZipFile(jar) as content:
            mod = json.loads(content.read("fabric.mod.json"), strict=False)
        index[project] = {"title": about["title"], "slug": about["slug"], "mod": mod["id"], "version": version["version_number"],
                          "jar": jar.name, "needs": needs, "popular": popular}
        write(INDEX, index)
        todo += [(need, False) for need in needs]
        print(f"{len(index)}: {about['title']} {version['version_number']}", flush=True)


def with_needs(index, projects):
    found = {}
    todo = list(projects)
    while todo:
        project = todo.pop()
        if project in index and project not in found:
            found[project] = index[project]
            todo += index[project]["needs"]
    return found


def play(index, projects, kind, options):
    """@return what the report of the game says and why there may be none"""
    folder = HERE / kind
    jars = sorted(entry["jar"] for entry in with_needs(index, projects).values())
    command = [sys.executable, "-I", str(ROOT / "scripts" / "gametest.py"), "--version", options.version, "--mods", str(MODS), "--with", *jars,
               "--dir", str(folder), "--times", str(options.times), "--timeout", str(options.timeout)]
    if options.java:
        command += ["--java", options.java]
    command += ["--join"] if kind == "join" else ["--join-world"] if kind == "world" else ["--only-toggle", "--toggle", *[index[project]["mod"] for project in projects]]
    subprocess.run(command, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    return read(folder / "report.json", [] if kind == "toggle" else {}), reason(folder / "output.log")


def reason(log):
    """The line of the log that says best why the game has ended."""
    if not log.exists():
        return "the game did not start"
    lines = log.read_text(encoding="utf-8", errors="replace").splitlines()
    for pattern in (r"^\s+- (Mod|Install|Replace|Remove) .*", r"^Caused by: .*", r".*(Exception|Error): .*"):
        found = [line.strip() for line in lines if re.match(pattern, line)]
        if found:
            return found[-1 if pattern.startswith("^Caused") else 0][:300]
    return lines[-1].strip()[:300] if lines else "an empty log"


def run(options):
    index = read(INDEX, {})
    for kind in options.only:
        done = read(HERE / f"{kind}.json", {})
        waiting = [project for project, entry in index.items() if project not in done]
        batches = [waiting[start:start + options.batch] for start in range(0, len(waiting), options.batch)]
        while batches:
            batch = batches.pop(0)
            report, why = play(index, batch, kind, options)
            if kind == "toggle":
                seen = {entry["mod"]: entry for entry in report}
                found = {project: seen[index[project]["mod"]] for project in batch if index[project]["mod"] in seen}
            else:
                found = {project: report[index[project]["jar"]] for project in batch if index[project]["jar"] in report}
            done.update(found)
            rest = [project for project in batch if project not in found]
            if rest and (HERE / kind / "output.log").exists():
                (HERE / "logs").mkdir(exist_ok=True)
                shutil.copy2(HERE / kind / "output.log", HERE / "logs" / f"{kind}-{index[rest[0]]['slug']}-{len(batch)}.log")
            if len(batch) == 1 and rest:
                done[rest[0]] = {"crash": why}
            elif rest:
                # somewhere in there is the one that ends the game
                half = (len(rest) + 1) // 2
                batches[:0] = [part for part in (rest[:half], rest[half:]) if part]
            write(HERE / f"{kind}.json", done)
            print(f"{kind}: {len(done)} of {len(index)}, {sum(map(len, batches))} to go", flush=True)


def cell(text):
    return " ".join(str(text).split()).replace("|", "\\|")[:160]


def turning(found):
    if "crash" in found:
        return "not tested: " + cell(found["crash"])
    if found.get("stuck"):
        return "restart, the game would crash without it"
    if found["problems"]:
        return "restart" if found["problems"] == ["no switch"] else "problem: " + cell(found["problems"][0])
    if found["open"]:
        return f"live, {len(found['open'])} of {found['hooks']} hooks stay"
    return "live" if found["runsOn"] or found["callbacks"] else "live, the test saw nothing of it"


def adding(found, world):
    """@param found what the test without a window says, it looks at every changed class"""
    if "crash" in found:
        return "not tested: " + cell(found["crash"])
    if found["broken"]:
        return "problem: " + cell(found["broken"][0])
    if world.get("crash"):
        return "problem: " + cell(world["crash"])
    if not found["problem"] and not world["problem"]:
        return "live, with errors: " + cell(world["notes"][0]) if world["notes"] else "live"
    problem = found["problem"] or world["problem"]
    missing = sorted(set(re.findall(r" of (?:mod '[^']*' \()?([\w-]+)\)?, which is missing", problem)))
    return "restart: " + (f"it needs {' and '.join(missing)}, which is not in the game" if missing else cell(problem))


def table(options):
    index = read_all("index.json")
    results = {kind: read_all(f"{kind}.json") for kind in ("toggle", "join", "world")}
    rows = []
    for project, entry in sorted(index.items(), key=lambda item: item[1]["title"].lower()):
        toggled, joined, world = (results[kind].get(project) for kind in ("toggle", "join", "world"))
        if toggled and joined and world:
            rows.append((entry, turning(toggled), adding(joined, world)))
    live = [sum(row[column].startswith("live") for row in rows) for column in (1, 2)]
    print(f"# Compatibility\n\n{len(rows)} popular mods from Modrinth in Minecraft {options.version.split('-')[0]}, tried by `scripts/compat.py`. "
          f"{live[0]} of them turn off and on live, {live[1]} can be added while the game runs.\n")
    print("\"live\" works right away, \"restart\" waits for the next start. A mod that needs another one can be added together with it, "
          "if that one is live too. \"The test saw nothing of it\" means that the mod did nothing while the test ran, so nobody could see it stop. "
          "\"With errors\" means that the game went on, but the mod or another one complained in the log within a second.\n")
    print("| Mod | Version | Off and on | Adding |\n|---|---|---|---|")
    for entry, off, new in rows:
        print(f"| [{cell(entry['title'])}](https://modrinth.com/mod/{entry['slug']}) | {cell(entry['version'])} | {off} | {new} |")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("action", choices=("fetch", "run", "table"))
    parser.add_argument("--version", default="1.21.11-0.19.5", help="folder in the launcher's versions")
    parser.add_argument("--count", type=int, default=100)
    parser.add_argument("--part", default="1/1", help="like 3/20")
    parser.add_argument("--batch", type=int, default=12)
    parser.add_argument("--times", type=int, default=5)
    parser.add_argument("--timeout", type=int, default=600)
    parser.add_argument("--only", nargs="*", choices=("toggle", "join", "world"), default=["toggle", "join", "world"])
    parser.add_argument("--java")
    options = parser.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")
    if options.action == "fetch":
        fetch(options.version.split("-")[0], options.count, options.part)
    elif options.action == "run":
        run(options)
    else:
        table(options)


if __name__ == "__main__":
    main()
