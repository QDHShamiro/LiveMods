# LiveMods

Turn Minecraft mods on and off, add new ones and remove them while the game keeps running. By QDHShamiro.

> Work in progress. There is no release yet. It runs with Fabric on every Minecraft version from 1.19.2 to 26.4.1. Every change is tried in the real game on 19 of them. The big mods like Sodium, Iris and Litematica have only been tried on 1.21.11 so far.

## What it does

Press **F12**, or use the LiveMods button on the title screen and in the pause menu.

- Click a mod and it is off. Click again and it is back.
- Search Modrinth and CurseForge, or paste a link to a GitHub project. The mod joins the game you are in, together with the mods it needs.
- Drop a jar, a resource pack or a shader pack onto the window, or put a jar into the mods folder.
- Turn resource packs on and off, and shader packs if you have Iris.
- Save which mods are on as a profile. It can turn itself on when you join a certain server, and back when you leave.
- Turn a profile on and mods you do not have any more come back into the running game: from the removed ones, or the same file from Modrinth.
- Load a profile of another launcher (Modrinth App, Prism, CurseForge and others), a Modrinth pack (`.mrpack`) or any mods folder. Its mods join while you play, the ones it does not have go off. The other launcher keeps its files.
- Take back the last change with Ctrl + Z. Removed mods wait in `livemods/removed`, nothing is deleted.

## When a restart is needed

Not every mod can do this live, and the card of the mod says so.

| Card | Meaning |
| --- | --- |
| Live | Goes off and on right away. |
| Restart | Goes off right away except for some parts, which stop after a restart. Or it cannot go off at all while the game runs, because the game would crash. Click the card to see which. |
| Off after restart | Still runs, the next start leaves it out. |
| On after restart | Comes back with the next start. |
| Partly off | Off, but some of its code or a thread of its own goes on until a restart. |
| After restart | Could not join the running game and starts with the next one. |
| Always on | The game or other mods do not work without it, for example Fabric API. |

These cannot join a running game, they start with the next one:

- mods that have to run before the game starts, like Sodium or Lithium
- mods that change how a part of the game is built that already exists
- mods that need another one you do not have

Mods with new blocks and items can join. If you are in your own world, it loads its recipes, loot and tags again. A server only knows them if it has the mod too.

Once they are in the game, many of them still go off and on live. Sodium does. Lithium does not: it takes tables away from the game that it no longer needs, and without Lithium the game would miss them.

For everything else there is a quick restart. The next game loads in the background while you go on playing. When it is ready you switch over with one click, and you are back on the same server or in the same world. If it does not start, nothing is lost and you just go on.

That needs Minecraft 1.20 or newer, but not 26.3, and enough free memory for a second game. Otherwise the game closes first, starts again and brings you back.

Boost is a setting that is off at first. With it LiveMods may change parts of the game that are already in use, so more mods can join without a restart.

## Good to know

- If two mods replace the same piece of the game, only one of them has it. Turning that one off gives you the original, not the other mod's.
- Commands that a mod adds to a world may only show up after `/reload`.
- A mod that looks for other mods only at the start does not see one that joined later.
- A profile made for another version of Minecraft gets each mod in the version for yours, if Modrinth has it. The settings of a pack only come in where you have none yet.
- If the game crashes at the start right after a change, LiveMods takes the file changes back. That does not help with a mod that has joined live and only crashes at a later start.

## What it sends

No statistics and no accounts. LiveMods talks to Modrinth, CurseForge and GitHub, and only for what you do in the menu. While the menu is open it looks for updates. For that it sends checksums of your mod files to Modrinth. A profile with mods you do not have asks Modrinth for them, by their checksum or their name, also when it turns itself on for a server. The key for CurseForge is your own and stays on your computer.

Downloads are compared with their checksum if the site has one. LiveMods cannot tell whether a mod is harmless, so only add what you trust.

## Building

You need Java 25.

```
./gradlew build
```

The mod is in `mod/versions/<Minecraft version>/build/libs`, one jar for each. `./gradlew :mod:1.21.11:build --configure-on-demand` builds only that one. How the parts fit together is in [CONTRIBUTING.md](CONTRIBUTING.md).

## License

LGPL-3.0-only with a few [additional terms](ADDITIONAL-TERMS.md), in short:

- You may use, change and share it, also for money. Put it into modpacks as you like.
- Whoever shares a changed version has to publish the source of LiveMods in it under the same license.
- "LiveMods by QDHShamiro" stays visible in the menu.
- A changed version needs its own name and has to say that it is not the original.

You want to use the code in something closed? [Ask](COMMERCIAL.md).

Letters: [Inter](https://rsms.me/inter/), SIL Open Font License. Icons: [Lucide](https://lucide.dev), ISC License.

LiveMods is not an official Minecraft product and has nothing to do with Mojang or Microsoft.
