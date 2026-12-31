#!/usr/bin/env python3
"""Tries popular mods from Modrinth with LiveMods: turning them off and on, and adding them to the running game.

    python scripts/compat.py fetch --count 100
    python scripts/compat.py run
    python scripts/compat.py table > docs/compat-1.21.11.md

It can be stopped at any time and goes on where it was. All of it is in run/compat, the launcher only lends the game.
With --part 3/20 a computer only does its share, the table reads the results of all parts from folders in run/compat.
"fetch --mods sodium iris" takes these mods and not the popular ones, "show" says what was found out about each of them.

GitHub does the same: "plan" tells its computers what to do. A push to a branch below mass/ tries the popular mods, a push
to mass/from-200 the hundred after the first 200, and one below try/ only those in .github/try.txt. Each line there is one computer: 1.21.11 join world sodium iris
The list in there now has the mods that broke most often: push to try/quick for an answer within two minutes.

"update" on such a line starts the game with the version before of each named mod and puts the newest one in its place.
"""
import argparse
import concurrent.futures
import hashlib
import http.client
import io
import json
import os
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
KINDS = ("toggle", "join", "world")
# only for mods that were named, the popular ones have no old version at hand
ASKED = (*KINDS, "update")
OLD, NEW = "0.19.5", "0.20.1"
# the Java and the loader for each version of Minecraft
GAMES = {"1.20.1": (17, OLD), "1.21.1": (21, OLD), "1.21.4": (21, OLD), "1.21.8": (21, OLD), "1.21.11": (21, NEW), "26.1.2": (25, OLD), "26.2": (25, NEW),
         "26.4.1": (25, NEW)}
# how many computers share the popular mods: GitHub runs 20 at once, and 26.4.1 takes longer to start
PARTS = {"1.21.11": 9, "26.4.1": 11}
GAMES_AT_ONCE = 3
LONGEST = ("update", "world", "toggle", "join")
ENDED = "the game ended when it was added"
STOPPED = "the test took too long and was stopped"
KILLED = "something has killed the game from outside"
FROZEN = "the game froze"
TOO_EARLY = "Java does not take its code while the game runs"
# a mod that came inside of another one
RUNS = "is running already"
# the test prints it before it turns the first mod off
TOUCHED = "LiveMods test: from here on mods go off and on"
# what the loader brings itself, or the test
# the same broken pack.mcmeta is reported for every section that the game reads from it
METADATA = r"(Couldn't load \S+) \w+ (metadata)"
# the two checks of the game against drawing from another thread, which one stops the thread depends on the moment
OFF_THREAD = r"Close the existing render pass before performing additional commands|Rendersystem called from wrong thread"
BUILT_IN = r"minecraft|java|fabricloader|fabric|fabric-api.*|fabric-.*-v\d+|mixinextras|livemods.*"
# projects with another name than their mod
NAMES = {"cloth-config2": "cloth-config", "yet_another_config_lib_v3": "yacl", "yet_another_config_lib": "yacl", "player_animation_library": "playeranimationlibrary"}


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
    """What all parts have found, put together. The games have files with such names as well."""
    return {key: value for path in [HERE / name, *sorted(HERE.glob(f"part-*/{name}"))] for key, value in read(path, {}).items()}


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    part = path.with_name(path.name + ".part")
    part.write_text(json.dumps(value, indent=1), encoding="utf-8")
    part.replace(path)


def plan(options):
    """What GitHub's computers have to do, as outputs of a step."""
    if options.list:
        lines = [line.split() for line in options.list.read_text(encoding="utf-8").splitlines() if line.strip()]
        plays = [{"minecraft": minecraft, "name": f"{number}", "wanted": "--mods " + " ".join(word for word in words if word not in ASKED),
                  "kinds": " ".join(kind for kind in ASKED if kind in words) or " ".join(KINDS)} for number, (minecraft, *words) in enumerate(lines, 1)]
    else:
        later = re.match(r"mass/from-(\d+)", options.branch)
        wanted = f"--from {later[1]} --count 100" if later else "--count 200"
        plays = [{"minecraft": minecraft, "name": f"{part}", "wanted": f"{wanted} --part {part}/{parts}", "kinds": " ".join(KINDS)}
                 for minecraft, all_parts in PARTS.items() for parts in [(all_parts + 1) // 2 if later else all_parts] for part in range(1, parts + 1)]
    for play in plays:
        play["java"], play["loader"] = GAMES[play["minecraft"]]
    print("games=" + json.dumps(sorted({play["minecraft"] for play in plays})))
    print("plays=" + json.dumps(plays))


def named(name):
    """The project with this name in its web address. A wrong one must not end the test of all others."""
    try:
        return ask(f"project/{name}")["id"]
    except urllib.error.HTTPError as problem:
        if problem.code != 404:
            raise
        print(f"no mod is called {name}", flush=True)
        return None


def project_of(mod):
    """The project of a mod that another one needs. Not every author tells Modrinth about that."""
    if re.fullmatch(BUILT_IN, mod):
        return None
    for name in dict.fromkeys((NAMES.get(mod, mod), mod.replace("_", "-"), mod.replace("_", ""), mod.replace("-", ""))):
        try:
            return ask(f"project/{name}")["id"]
        except urllib.error.HTTPError as problem:
            if problem.code != 404:
                raise
    return None


def inside(content):
    """Ids of the mods that a jar brings along."""
    for name in content.namelist():
        if re.fullmatch(r"META-INF/jars/[^/]+\.jar", name):
            with zipfile.ZipFile(io.BytesIO(content.read(name))) as inner:
                if "fabric.mod.json" in inner.namelist():
                    mod = json.loads(inner.read("fabric.mod.json"), strict=False)
                    yield from (mod["id"], *mod.get("provides", []), *inside(inner))


def download(about, version):
    """@return the name of its jar in the folder for mods"""
    file = next((entry for entry in version["files"] if entry["primary"]), version["files"][0])
    jar = MODS / re.sub(r"[^\w.-]", "_", f"{about['slug']}-{version['version_number']}.jar")
    if not jar.exists():
        data = load(file["url"])
        if hashlib.sha512(data).hexdigest() != file["hashes"]["sha512"]:
            sys.exit(f"{file['url']} is not the file it should be")
        jar.parent.mkdir(parents=True, exist_ok=True)
        jar.write_bytes(data)
    return jar.name


def version_before(versions, newest):
    """The release before this one, or whatever came before it."""
    older = [entry for entry in versions[versions.index(newest) + 1:] if entry["version_number"] != newest["version_number"]]
    return next((entry for entry in older if entry["version_type"] == "release"), older[0] if older else None)


def fetch(minecraft, options):
    """Fills the index: project id -> title, mod id, version, jar and the projects it needs."""
    share, parts = map(int, options.part.split("/"))
    index = read(INDEX, {})
    facets = [["project_type:mod"], ["categories:fabric"], [f"versions:{minecraft}"], ["client_side:required", "client_side:optional"]]
    wanted = [found for found in map(named, options.mods) if found] or [
        hit["project_id"] for offset in range(options.first, options.first + options.count, 100)
        for hit in ask("search", facets=facets, index="downloads", limit=min(100, options.first + options.count - offset), offset=offset)["hits"]][share - 1::parts]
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
        about = ask(f"project/{project}")
        jar = MODS / download(about, version)
        needs = [entry["project_id"] for entry in version["dependencies"] if entry["dependency_type"] == "required" and entry["project_id"]]
        with zipfile.ZipFile(jar) as content:
            mod = json.loads(content.read("fabric.mod.json"), strict=False)
            brings = list(inside(content))
        known = {entry["mod"]: other for other, entry in index.items()}
        for name in sorted(set(mod.get("depends", {})) - set(brings)):
            need = known.get(name) or project_of(name)
            if need and need not in (project, *needs):
                needs.append(need)
        index[project] = {"title": about["title"], "slug": about["slug"], "mod": mod["id"], "version": version["version_number"],
                          "jar": jar.name, "needs": needs, "brings": brings + mod.get("provides", []), "popular": popular}
        before = version_before(versions, version) if popular and options.mods else None
        if before:
            index[project]["old"] = download(about, before)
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


def play(index, projects, kind, options, place):
    """
    @param place games that run at the same time have different ones
    @return what the report of the game says, and its log
    """
    folder = HERE / f"{kind}-{place}"
    needed = with_needs(index, projects)
    later = sorted(needed[project]["jar"] for project in projects) if kind == "update" else []
    jars = sorted(entry["old"] if kind == "update" and project in projects else entry["jar"] for project, entry in needed.items())
    command = [sys.executable, "-I", str(ROOT / "scripts" / "gametest.py"), "--version", options.version, "--mods", str(MODS), "--with", *jars,
               "--dir", str(folder), "--times", str(options.times), "--timeout", str(options.timeout)]
    if options.together:  # a computer of GitHub has 16 GB for all of them
        command += ["--ram", "2560m"]
    if options.java:
        command += ["--java", options.java]
    if kind == "update":
        command += ["--join-world", "--later", *later]
    else:
        command += ["--join"] if kind == "join" else ["--join-world", "--short"] if kind == "world" else ["--only-toggle", "--toggle", *[index[project]["mod"] for project in projects]]
    if options.screens and kind != "join":
        command = ["xvfb-run", "-a", "-n", str(100 + 20 * place), "-s", "-screen 0 1280x720x24", *command]
    log = folder / "output.log"
    log.unlink(missing_ok=True)
    rescue = folder / "livemods" / "rescue.log"
    for _ in range(2):
        rescue.unlink(missing_ok=True)
        (folder / "livemods" / "crashed.json").unlink(missing_ok=True)  # else a mod that was there when another one crashed never gets its turn
        said = subprocess.run(command, env={**os.environ, "MALLOC_ARENA_MAX": "2"}, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True, encoding="utf-8", errors="replace").stdout
        if "exit no end after" in said and log.exists():  # that is no fault of the mod it was busy with
            with log.open("a", encoding="utf-8") as output:
                output.write(f"\n{STOPPED}\n")
        killed = "exit -9 after" in said and log.exists()
        if killed:  # no memory left, or the rescue of LiveMods took it for frozen
            frozen = rescue.exists() and "the game is frozen" in rescue.read_text(encoding="utf-8", errors="replace")
            end = FROZEN if frozen else KILLED
            print(f"{end} with {', '.join(index[project]['slug'] for project in projects)}", flush=True)
            with log.open("a", encoding="utf-8") as output:
                output.write(f"\n{end}\n")
            if frozen:  # another try would hide it, that mod does not join a second time
                break
        ended = re.search(r"^exit (-?\d+) after", said, re.MULTILINE)
        if ended and ended[1] not in ("0", "-9") and log.exists():
            with log.open("a", encoding="utf-8") as output:
                output.write(f"\nexit code of the game: {ended[1]}\n")
        if log.exists() and not killed:  # else there was no screen for it
            break
    return read(folder / "report.json", [] if kind == "toggle" else {}), log


def lines_of(log):
    # flite reads texts aloud, no computer of GitHub has it and the game goes on without
    return [line for line in log.read_text(encoding="utf-8", errors="replace").splitlines() if "flite" not in line] if log.exists() else []


def complaint(lines):
    """What makes a message the same as one of another game: its first line with a word in it, and the error below."""
    other = rf"\b({'|'.join(ASKED)})-\d+\b|0x[0-9a-f]+|@[0-9a-f]{{4,}}|\d+"  # each game has a folder of its own
    words = [re.sub(other, "#", " ".join(line.split()))[:300] for line in lines if re.search(r"[^\W\d_]", line)]
    error = next((line for line in words[1:] if re.match(r"[\w$]+(\.[\w$#]+)+(:|$)", line)), None)
    first = [re.sub(METADATA, r"\1 \2", line) for line in words[:1]]
    if error and first and "Uncaught exception in thread" in first[0]:
        error = re.sub(OFF_THREAD, "drawing from another thread", error)
    return " | ".join(filter(None, (*first, error)))


def complaints(log):
    """What the mods complain about when the game starts with them. That is no fault of LiveMods."""
    messages = re.split(r"^\[[\d:.]+\] \[[^\n]*?/(\w+)\]:? ?", "\n".join(lines_of(log)).split(TOUCHED)[0], flags=re.MULTILINE)
    return {complaint(text.splitlines()): 1 for level, text in zip(messages[1::2], messages[2::2]) if level in ("WARN", "ERROR", "FATAL")}


def new_in(notes, usual):
    """The notes that are not there when the game starts with the mod."""
    found = []
    for note in notes:
        text = note.split(": ", 1)[-1]
        message, _, error = text.rpartition(" | ")
        lines = [*message.splitlines(), error] if re.match(r"[\w$]+(\.[\w$]+)+(:|$)", error) and message else text.splitlines()
        if complaint(lines) not in usual:
            found.append(note)
    return found


def reason(log):
    """The line of the log that says best why the game has ended."""
    if not log.exists():
        return "the game did not start"
    lines = [line for line in lines_of(log) if not re.search(r"\b(recommends|suggests)\b", line)]
    for end in (FROZEN, STOPPED, KILLED):
        if end in lines:
            return end
    for pattern in (r"^\s+- (Mod|Install|Replace|Remove) .*", r"^Caused by: .*", r".*(Exception|Error): .*"):
        found = [line.strip() for line in lines if re.match(pattern, line)]
        if found:
            return found[-1 if pattern.startswith("^Caused") else 0][:300]
    return lines[-1].strip()[:300] if lines else "an empty log"


def suspect(index, projects, log):
    """The one of these mods that the log has blamed last."""
    blamed = re.findall(r"(?:from mod |for mod |provided by ')([\w-]+)", "\n".join(lines_of(log)))
    return next((project for name in reversed(blamed) for project in projects if index[project]["mod"] == name), None)


def run(options):
    index = read(INDEX, {})
    known = {kind: read(HERE / f"{kind}.json", {}) for kind in options.only}
    usual = read(HERE / "usual.json", {})
    waiting = {kind: [project for project, entry in index.items() if project not in known[kind] and (kind != "update" or "old" in entry)]
               for kind in options.only}
    # the longest games first, else the others wait for the last one at the end
    todo = [(kind, waiting[kind][start:start + options.batch]) for kind in sorted(options.only, key=LONGEST.index) for start in range(0, len(index), options.batch)]
    places = list(range(GAMES_AT_ONCE if options.together else 1))
    playing = {}
    with concurrent.futures.ThreadPoolExecutor(len(places)) as pool:
        while todo or playing:
            while todo and places:
                kind, projects = todo.pop(0)
                if projects:
                    place = places.pop()
                    playing[pool.submit(play, index, projects, kind, options, place)] = kind, projects, place, time.monotonic()
            for game in concurrent.futures.wait(playing, return_when=concurrent.futures.FIRST_COMPLETED).done:
                kind, projects, place, start = playing.pop(game)
                report, log = game.result()
                if kind == "toggle":
                    usual.update(complaints(log))
                    write(HERE / "usual.json", usual)
                again = learn(index, known[kind], kind, projects, report, log)
                places.append(place)
                todo[:0] = [(kind, part) for part in again]
                write(HERE / f"{kind}.json", known[kind])
                print(f"{kind}: {len(known[kind])} of {len(index)}, {len(projects)} mods took {time.monotonic() - start:.0f} s", flush=True)


def learn(index, known, kind, projects, report, log):
    """
    Notes what a game has found out about these mods.

    @return which of them have to play again, and with whom
    """
    if kind == "toggle":
        seen = {entry["mod"]: entry for entry in report}
        found = {project: seen[index[project]["mod"]] for project in projects if index[project]["mod"] in seen}
    else:
        found = {project: report[index[project]["jar"]] for project in projects if index[project]["jar"] in report}
    if kind != "toggle" and len(projects) > 1 and found and (len(projects) > len(found) or any(entry.get("crash") for entry in found.values())):
        # the game ended before what they need had its turn
        found = {project: entry for project, entry in found.items() if "which is missing" not in (entry.get("problem") or "")}
    for entry in found.values():
        if entry.get("crash") == ENDED:
            entry["crash"] = f"{ENDED}: {reason(log)}"
    # the test has its answer before the world closes, and that may be what never ends
    if kind != "toggle" and FROZEN in lines_of(log):
        if len(projects) > 1:
            half = (len(projects) + 1) // 2
            return [projects[:half], projects[half:]]
        found = {projects[0]: {**found.get(projects[0], {}), "crash": FROZEN}}
    # new chunks only show up in the log
    broken = next((line for line in lines_of(log) if "Error executing task on Chunk source" in line), None) if kind == "world" else None
    if broken and len(projects) == 1:
        for entry in found.values():
            entry["crash"] = entry.get("crash") or f"new chunks break: {reason(log)}"
    elif broken:
        print(f"new chunks break with one of {', '.join(index[project]['slug'] for project in projects)}: {reason(log)}", flush=True)
    known.update(found)
    rest = [project for project in projects if project not in found]
    ended = next((project for project, entry in found.items() if entry.get("crash") or entry.get("over")), None)
    guilty = ended or suspect(index, rest, log)
    if (ended or rest) and log.exists():
        (HERE / "logs").mkdir(exist_ok=True)
        shutil.copy2(log, HERE / "logs" / f"{kind}-{index[guilty or rest[0]]['slug']}-{len(projects)}.log")
    if len(projects) == 1 and rest:
        known[rest[0]] = {"crash": reason(log)}
        return []
    if ended:
        return [rest] if rest else []
    # somewhere in there is the one that ends the game
    half = (len(rest) + 1) // 2
    parts = [[guilty], [project for project in rest if project != guilty]] if guilty else [rest[:half], rest[half:]]
    return [part for part in parts if part]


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


def adding(found, world, usual):
    """
    @param found what the test without a window says, it looks at every changed class
    @param usual what the mods complain about when the game starts with them
    """
    found, world = ({**result, "problem": None} if RUNS in (result.get("problem") or "") else result for result in (found, world))
    if "crash" in found:
        return "not tested: " + cell(found["crash"])
    if found["problem"] == TOO_EARLY and not world["problem"] and not world.get("crash"):
        found = {**found, "problem": None}  # some code asks for the running game, and that test is over before there is one
    if found["broken"]:
        return "problem: " + cell(found["broken"][0])
    if world.get("crash"):
        return "problem: " + cell(world["crash"])
    if not found["problem"] and not world["problem"]:
        waits = len(world.get("waits") or [])
        live = f"live, {waits} hook{'s' * (waits > 1)} from the next start on" if waits else "live"
        notes = new_in(world["notes"], usual)
        return f"{live}, with errors: {cell(notes[0])}" if notes else live
    problem = found["problem"] or world["problem"]
    missing = sorted(set(re.findall(r" of (?:mod '[^']*' \()?([\w-]+)\)?, which is missing", problem)))
    return "restart: " + (f"it needs {' and '.join(missing)}, which is not in the game" if missing else cell(problem))


def updating(found, usual):
    if found.get("crash"):
        return "problem: " + cell(found["crash"])
    if found["problem"]:
        return "restart: " + cell(found["problem"])
    notes = new_in(found["notes"], usual)
    return "live, with errors: " + cell(notes[0]) if notes else "live"


def table(options):
    index = read_all("index.json")
    results = {kind: read_all(f"{kind}.json") for kind in KINDS}
    usual = read_all("usual.json")
    rows = []
    for project, entry in sorted(index.items(), key=lambda item: item[1]["title"].lower()):
        toggled, joined, world = (results[kind].get(project) for kind in KINDS)
        if toggled and joined and world:
            rows.append((entry, turning(toggled), adding(joined, world, usual)))
    live = [sum(row[column].startswith("live") for row in rows) for column in (1, 2)]
    print(f"# Compatibility\n\n{len(rows)} popular mods from Modrinth in Minecraft {options.version.split('-')[0]}, tried by `scripts/compat.py`. "
          f"{live[0]} of them turn off and on live, {live[1]} can be added while the game runs.\n")
    print("\"live\" works right away, \"restart\" waits for the next start. A mod that needs another one can be added together with it, "
          "if that one is live too. \"The test saw nothing of it\" means that the mod did nothing while the test ran, so nobody could see it stop. "
          "\"With errors\" means that the game went on, but within a second there was an error in the log that is not there when the game starts "
          "with the mod.\n")
    print("| Mod | Version | Off and on | Adding |\n|---|---|---|---|")
    for entry, off, new in rows:
        print(f"| [{cell(entry['title'])}](https://modrinth.com/mod/{entry['slug']}) | {cell(entry['version'])} | {off} | {new} |")


def show(options):
    """One line for each mod, for people who want to repair something."""
    index = read_all("index.json")
    results = {kind: read_all(f"{kind}.json") for kind in ASKED}
    usual = read_all("usual.json")
    for project, entry in sorted(index.items(), key=lambda item: item[1]["slug"]):
        toggled, joined, world, updated = (results[kind].get(project) for kind in ASKED)
        words = [f"off and on: {turning(toggled)}"] if toggled else []
        fine = {"broken": [], "problem": None, "notes": []}
        words += [f"adding: {adding(joined or fine, world or fine, usual)}"] if joined or world else []
        words += [f"waits: {cell(hook)}" for hook in sorted({hook for result in (joined, world) for hook in (result or fine).get("waits", [])})]
        words += [f"{when}: {cell(note)}" for when, result in (("start", joined), ("world", world))
                  for note in new_in((result or fine).get("notes", []), usual)[:3]]
        if updated:
            words += [f"update from {entry['old']}: {updating(updated, usual)}"]
            words += [f"update: {cell(note)}" for note in new_in(updated.get("notes", []), usual)[:3]]
        print(f"{entry['slug']} {entry['version']}\n    " + "\n    ".join(words))


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("action", choices=("plan", "fetch", "run", "show", "table"))
    parser.add_argument("--version", default="1.21.11-0.19.5", help="folder in the launcher's versions")
    parser.add_argument("--count", type=int, default=100)
    parser.add_argument("--from", dest="first", type=int, default=0, help="leave out this many of the most popular ones")
    parser.add_argument("--branch", default="", help="what plan was started by")
    parser.add_argument("--part", default="1/1", help="like 3/20")
    parser.add_argument("--mods", nargs="+", default=[], help="names of projects on Modrinth, not the popular ones")
    parser.add_argument("--list", type=Path, help="a file with mods for plan")
    parser.add_argument("--together", action="store_true", help=f"play {GAMES_AT_ONCE} games at the same time")
    parser.add_argument("--screens", action="store_true", help="give each game its own screen that nobody sees, needs xvfb")
    parser.add_argument("--batch", type=int, default=12)
    parser.add_argument("--times", type=int, default=5)
    parser.add_argument("--timeout", type=int, default=600)
    parser.add_argument("--only", nargs="*", choices=ASKED, default=KINDS)
    parser.add_argument("--java")
    options = parser.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")
    if options.action == "fetch":
        fetch(options.version.split("-")[0], options)
    else:
        {"plan": plan, "run": run, "show": show, "table": table}[options.action](options)


if __name__ == "__main__":
    main()
