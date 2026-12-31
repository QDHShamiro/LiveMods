#!/usr/bin/env python3
"""Runs the game test in the real Minecraft of the Modrinth App, next to the original jars of other mods.

    gradlew :mod:1.21.11:assemble
    python scripts/gametest.py --with freelook-1.2.8.jar --toggle freelook

Nothing in the folders of the launcher is changed, the game gets a folder of its own.
"""
import argparse
import json
import os
import shutil
import subprocess
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SYSTEM = {"win32": "windows", "darwin": "osx"}.get(sys.platform, "linux")
META = Path(os.environ.get("MODRINTH_META", Path(os.environ.get("APPDATA", "~")).expanduser() / "ModrinthApp" / "meta"))


def allowed(entry):
    """The rules Mojang puts on a library, for this system on x64."""
    result = "rules" not in entry
    for rule in entry.get("rules", []):
        system = rule.get("os", {})
        if system.get("name", SYSTEM) == SYSTEM and system.get("arch", "x86_64") == "x86_64":
            result = rule["action"] == "allow"
    return result


def path_of(entry):
    """Where a library is, below the folder for all of them."""
    path = entry.get("downloads", {}).get("artifact", {}).get("path")
    if path:
        return path
    group, name, version, *classifier = entry["name"].split(":")
    return f"{group.replace('.', '/')}/{name}/{version}/{'-'.join([name, version, *classifier])}.jar"


LOOK = 12  # LiveMods ends a frozen game after 30 seconds


def wait(process, java, threads, timeout):
    """Writes down every few seconds what the game is doing, so a test that got stuck can be explained."""
    threads.unlink(missing_ok=True)
    jstack = Path(java).with_name("jstack.exe" if os.name == "nt" else "jstack")
    end = time.monotonic() + timeout
    while True:
        left = end - time.monotonic()
        try:
            return process.wait(max(0, min(LOOK, left)))
        except subprocess.TimeoutExpired:
            if left <= LOOK:
                raise
        if jstack.exists():
            with threads.open("a", encoding="utf-8") as output:
                try:
                    subprocess.run([str(jstack), "-l", str(process.pid)], stdout=output, stderr=subprocess.STDOUT, timeout=30, check=False)
                except subprocess.TimeoutExpired:
                    output.write("no answer\n")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--version", default="1.21.11-0.19.5", help="folder in the launcher's versions")
    parser.add_argument("--java", type=Path, default=next(iter(sorted((META / "java_versions").glob("*/bin/java.exe"))), "java"))
    parser.add_argument("--mods", type=Path, default=META.parent / "profiles" / "1.21.11" / "mods", help="where --with looks")
    parser.add_argument("--with", dest="jars", nargs="*", default=[], help="jars to copy from there, * works")
    parser.add_argument("--toggle", nargs="*", default=[], help="ids of the mods to turn off and on")
    parser.add_argument("--only-toggle", action="store_true", help="skip the tests of LiveMods itself")
    parser.add_argument("--shader", type=Path, help="shader pack to start with, needs Iris in --with")
    parser.add_argument("--short", action="store_true", help="for games that end soon: Java does not spend time on making its code perfect")
    parser.add_argument("--times", type=int, default=20)
    parser.add_argument("--dir", type=Path, default=ROOT / "run" / "gametest")
    parser.add_argument("--ram", default="3g")
    parser.add_argument("--timeout", type=int, default=900)
    parser.add_argument("--audit", action="store_true", help="no window, only load all changed classes and list hooks without a switch")
    parser.add_argument("--restart", action="store_true", help="no window, only check that the game can start itself again")
    parser.add_argument("--join", action="store_true", help="no window, load the whole game and then let the mods of --with join it")
    parser.add_argument("--join-world", action="store_true", help="open a world and then add the mods of --with, like a player")
    parser.add_argument("--later", nargs="*", default=[], help="with --join-world: jars that are added in the world, * works")
    parser.add_argument("--beside", action="store_true", help="only check that the next game loads next to this one and takes over")
    parser.add_argument("--rescue", choices=("halt", "hang"),
                        help="only check that the game comes back without a mod that breaks it like this")
    parser.add_argument("--print", action="store_true", help="only show the command")
    args = parser.parse_args()

    minecraft = args.version.split("-")[0]
    built = ROOT / "mod" / "versions" / minecraft / "build" / "gametest"
    own = sorted(built.glob("*.jar"))
    if not own:
        sys.exit(f"Build first: gradlew :mod:{minecraft}:assemble")
    game = args.dir.resolve()
    mods = game / "mods"
    shutil.rmtree(mods, ignore_errors=True)
    mods.mkdir(parents=True)
    others = {jar for name in args.jars for jar in args.mods.glob(name) if not jar.name.startswith("fabric-api-")}
    late = game / "late"  # not there when the game starts
    shutil.rmtree(late, ignore_errors=True)
    if args.join or args.join_world:
        late.mkdir()
    else:
        shutil.copytree(built / "late", late)
    # a game that has crashed in the middle of a test remembers which mods were off
    shutil.rmtree(game / "livemods", ignore_errors=True)
    shutil.rmtree(game / "screenshots", ignore_errors=True)
    # nobody answers at this address, the test only looks whether the profile comes and goes
    (game / "livemods").mkdir()
    (game / "livemods" / "profiles.json").write_text(json.dumps({"profiles": [
        {"name": "Test server", "on": [], "off": ["livemods-probe"], "servers": ["127.0.0.1:1"]}]}))
    (game / "menu.json").unlink(missing_ok=True)
    for jar in own:
        shutil.copy2(jar, mods)
    for jar in others:
        shutil.copy2(jar, late if args.join or args.join_world else mods)
    # what the test before has set does not count
    (game / "config" / "iris.properties").unlink(missing_ok=True)
    if args.shader:
        for folder in ("config", "shaderpacks"):
            (game / folder).mkdir(exist_ok=True)
        shutil.copy2(args.shader, game / "shaderpacks")
        (game / "config" / "iris.properties").write_text(f"shaderPack={args.shader.name}\nenableShaders=true\n")
    for jar in (jar for name in args.later for jar in args.mods.glob(name)):
        shutil.copy2(jar, late)
    natives = game / "natives"
    natives.mkdir(exist_ok=True)
    report = game / "report.json"
    report.unlink(missing_ok=True)
    options = "onboardAccessibility:false\nskipMultiplayerWarning:true\nsoundCategory_master:0.0\n"
    if os.name == "nt":
        options += "renderDistance:6\n"
    else:
        # GitHub's computers have no graphics card. Below 20 pictures a second the server is always late, and then it loads no chunks.
        options += ("renderDistance:3\nmenuBackgroundBlurriness:0\npanoramaScrollSpeed:0.0\nenableVsync:false\nmaxFps:260\nmipmapLevels:0\n"
                    'ao:false\nentityShadows:false\nparticles:2\nrenderClouds:"false"\n')
    (game / "options.txt").write_text(options)

    folder = META / "versions" / args.version
    version = json.loads((folder / f"{args.version}.json").read_text(encoding="utf-8"))
    classpath = [META / "libraries" / path_of(entry) for entry in version["libraries"] if entry.get("include_in_classpath", True) and allowed(entry)]
    missing = [str(path) for path in classpath if not path.exists()]
    if missing:
        sys.exit("Missing in the launcher: " + ", ".join(missing))
    classpath.append(folder / f"{args.version}.jar")

    command = [
        str(args.java), f"-Xmx{args.ram}", "-cp", os.pathsep.join(map(str, classpath)),
        f"-Djava.library.path={natives}", f"-Djna.tmpdir={natives}",
        f"-Dorg.lwjgl.system.SharedLibraryExtractPath={natives}", f"-Dio.netty.native.workdir={natives}",
        "-XX:+UnlockDiagnosticVMOptions", "-XX:+ShowHiddenFrames",  # most of what LiveMods makes is in hidden classes
        "-Dfabric.client.gametest=true", "-Dlivemods.trace=true",
        "-Dhttps.proxyHost=127.0.0.1", "-Dhttps.proxyPort=1",  # a test does not talk to Modrinth
        f"-Dlivemods.test.mods={','.join(args.toggle)}", f"-Dlivemods.test.times={args.times}", f"-Dlivemods.test.report={report}",
        version["mainClass"],
        "--username", "LiveModsTest", "--uuid", "0" * 32, "--accessToken", "0", "--version", args.version,
        "--gameDir", str(game), "--assetsDir", str(META / "assets"), "--assetIndex", version["assetIndex"]["id"],
        "--width", "854", "--height", "480",
    ]
    if args.shader:
        command[1:1] = ["-Dlivemods.test.shader=true"]
    if args.only_toggle:
        command[1:1] = ["-Dlivemods.test.only=true"]
    if args.join_world:
        command[1:1] = ["-Dlivemods.test.only=true", "-Dlivemods.test.join=true"]
    if args.beside:
        (game / "beside-check.txt").unlink(missing_ok=True)
        command[1:1] = ["-Dlivemods.test.beside=true"]
    if args.rescue:
        (game / "rescue-check.txt").unlink(missing_ok=True)
        command[1:1] = [f"-Dlivemods.test.break={args.rescue}"]
    if args.audit:
        command[1:1] = ["-XX:TieredStopAtLevel=1", f"-Dlivemods.audit={report}"]
    if args.restart:
        (game / "restart-check.txt").unlink(missing_ok=True)
        command[1:1] = ["-XX:TieredStopAtLevel=1", f"-Dlivemods.restart={report}"]
    if args.join:
        command[1:1] = ["-XX:TieredStopAtLevel=1", "-XX:ActiveProcessorCount=2", f"-Dlivemods.join={report}",
                        "-Dfabric.client.gametest.disableNetworkSynchronizer=true"]  # it stops the world when a mod sends packets in its own way
    if args.short and "-XX:TieredStopAtLevel=1" not in command:
        command[1:1] = ["-XX:TieredStopAtLevel=1"]
    if args.print:
        print(subprocess.list2cmdline(command))
        return
    start = time.monotonic()
    with (game / "output.log").open("w", encoding="utf-8") as output:
        process = subprocess.Popen(command, cwd=game, stdout=output, stderr=subprocess.STDOUT,
                                   creationflags=getattr(subprocess, "IDLE_PRIORITY_CLASS", 0) if args.audit or args.restart or args.join else 0)
        try:
            code = wait(process, args.java, game / "threads.txt", args.timeout)
        except subprocess.TimeoutExpired:
            process.kill()
            process.wait()
            code = f"no end after {args.timeout} s"
    print(f"exit {code} after {time.monotonic() - start:.0f} s, log in {game / 'output.log'}")
    results = json.loads(report.read_text(encoding="utf-8")) if report.exists() else []
    if args.restart or args.beside or args.rescue:
        # without this file the test has failed before anything could break
        expected = not args.rescue or (game / "rescue-check.txt").exists()
        while expected and not report.exists() and time.monotonic() - start < args.timeout:
            time.sleep(0.2)  # the second game is no child of this script
        time.sleep(0.2)
        results = json.loads(report.read_text(encoding="utf-8")) if report.exists() else {"started": False}
        print(f"second game after {time.monotonic() - start:.0f} s:", results)
        # with --beside and --rescue the test cannot end properly, because the game ends in the middle of it
        sys.exit(0 if (code == 0 or args.beside or args.rescue) and all(results.values()) else 1)
    if args.join:
        for jar, found in dict(results).items():
            state = "FAIL" if found["broken"] else "wait" if found["problem"] else "ok"
            print(f"{state:4} {jar}: " + (" ".join(found["problem"].split())[:300] if found["problem"] else
                  f"{len(found['mods'])} mods, {found['hooks']} hooks, {len(found['open'])} open, {found['ms']:.0f} ms"))
            for problem in found["broken"]:
                print("     ", " ".join(problem.split())[:300])
        sys.exit(0 if code == 0 and results and not any(found["broken"] for found in results.values()) else 1)
    if args.join_world:
        for jar, found in dict(results).items():
            state = "FAIL" if found["crash"] else "wait" if found["problem"] else "ok"
            print(f"{state:4} {jar}: " + " ".join((found["crash"] or found["problem"] or ", ".join(found["notes"]) or "no errors").split())[:300])
        sys.exit(0 if code == 0 and results and not any(found["crash"] for found in results.values()) else 1)
    if args.audit:
        for mod, found in dict(results).items():
            state = "FAIL" if found["broken"] else "open" if found["open"] else "ok"
            print(f"{state:4} {mod}: {found['hooks']} hooks, {len(found['open'])} open")
            for problem in found["broken"]:
                print("     ", " ".join(problem.split())[:300])
        sys.exit(0 if code == 0 and not any(found["broken"] for found in results.values()) else 1)
    if (game / "menu.json").exists():
        print("menu:", ", ".join(f"{name} {value:.1f}" for name, value in json.loads((game / "menu.json").read_text()).items()))
    for result in results:
        print(f"{'FAIL' if result['problems'] else 'ok':4} {result['mod']}: {result['hooks']} hooks, {len(result['open'])} open, "
              f"calls on/off {result['runsOn']}/{result['runsOff']}, first {result['firstMs']:.1f} ms, max {result['maxMs']:.1f} ms")
        for problem in result["problems"][:5]:
            print("     ", problem[:300])
    sys.exit(0 if code == 0 else 1)


if __name__ == "__main__":
    main()
