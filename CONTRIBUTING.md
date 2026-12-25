# Contributing

Bugs and ideas are welcome as [issues](https://github.com/QDHShamiro/LiveMods/issues). For a bug, please add the version of Minecraft and Fabric Loader, the mod it is about and `logs/latest.log`.

## The parts

- `engine/` has no Minecraft in it: the switches in front of the hooks of other mods, adding mods to the running game, the restart, the sources for downloads and the whole menu. Java 17.
- `mod/` connects the engine to Minecraft and Fabric API. The source is written for 1.21.11, [Stonecutter](https://stonecutter.kikugie.dev) changes it for the versions in `mod/versions`. What differs is listed in `mod/build.gradle.kts` or stands behind `//?` in the code.
- `mod/src/gametest` and `scripts/gametest.py` test it in the real game. Before 1.21.4 Fabric has no such tests, `mod/src/smoketest` stands in for them. `scripts/launcher.py` downloads the versions your launcher does not have.
- `scripts/fonts.py` makes the letters and icons.

## Changes

1. `./gradlew :engine:test` has to pass. The tests bring a tiny game of their own.
2. A fix comes with a test that fails without it.
3. Tabs, short comments that say why, no warnings from the compiler.

Do not copy code from mods whose license does not allow it.

## Your rights

You keep the copyright on what you write. By opening a pull request you say that it is yours to give, you put it under the [license](LICENSE) and [additional terms](ADDITIONAL-TERMS.md) of LiveMods, and you allow QDHShamiro to also offer it under other terms, as described in [COMMERCIAL.md](COMMERCIAL.md). If you do not want the last part, say so in the pull request before it is merged.
