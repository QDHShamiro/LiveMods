# Compatibility

205 popular mods from Modrinth in Minecraft 1.21.11, tried by `scripts/compat.py`. 194 of them turn off and on live, 135 can be added while the game runs.

"live" works right away, "restart" waits for the next start. A mod that needs another one can be added together with it, if that one is live too. "The test saw nothing of it" means that the mod did nothing while the test ran, so nobody could see it stop.

| Mod | Version | Off and on | Adding |
|---|---|---|---|
| [(Sodium) Chloride](https://modrinth.com/mod/chloride) | FABRIC-mc1.21.11-v2.0.3 | live | restart: it needs sodium, which is not in the game |
| [3D Skin Layers](https://modrinth.com/mod/3dskinlayers) | 1.12.0 | live | live |
| [[EMF] Entity Model Features](https://modrinth.com/mod/entity-model-features) | 3.3.17-fabric-1.21.11 | live | restart: it needs entity_texture_features, which is not in the game |
| [[ETF] Entity Texture Features](https://modrinth.com/mod/entitytexturefeatures) | 7.2.11-fabric-1.21.11 | live | restart: Its code for class_5375 has classes inside that need a restart |
| [Advanced Netherite](https://modrinth.com/mod/advanced-netherite) | fabric-2.4.0-mc1.21.11 | live, the test saw nothing of it | live |
| [Advancement Plaques](https://modrinth.com/mod/advancement-plaques) | 1.7.0 | live, the test saw nothing of it | live |
| [Almanac](https://modrinth.com/mod/almanac) | 1.6.2 | live | live |
| [AmbientSounds](https://modrinth.com/mod/ambientsounds) | 6.3.5 | live, the test saw nothing of it | live |
| [AppleSkin](https://modrinth.com/mod/appleskin) | 3.0.8+mc1.21.11 | live | live |
| [Architectury API](https://modrinth.com/mod/architectury-api) | 19.0.1+fabric | live | restart: It replaces comp_1187 in class_1959.class_5482, which Java only allows at the start |
| [Artifacts](https://modrinth.com/mod/artifacts) | 14.0.3 | live | live |
| [AttributeFix](https://modrinth.com/mod/attributefix) | 21.11.1 | live, the test saw nothing of it | live |
| [Axiom](https://modrinth.com/mod/axiom) | 6.2.1 | live | restart: Axiom has to run before the game starts |
| [BadOptimizations](https://modrinth.com/mod/badoptimizations) | 3.0.1 | live | restart: Its code for class_11631 has classes inside that need a restart |
| [Balm](https://modrinth.com/mod/balm) | 21.11.9.1+fabric-1.21.11 | live | live |
| [Better Advancements](https://modrinth.com/mod/better-advancements) | 0.4.8.54 | live, the test saw nothing of it | live |
| [Better Block Entities](https://modrinth.com/mod/better-block-entities) | 1.3.4+mc1.21.11 | live | restart: it needs sodium, which is not in the game |
| [Better Combat](https://modrinth.com/mod/better-combat) | 3.1.0+1.21.11-fabric | live | restart: It changes how class_9334 starts, and that has already happened |
| [Better Mount HUD](https://modrinth.com/mod/better-mount-hud) | 1.2.6 | live | live |
| [Better Ping Display [Fabric]](https://modrinth.com/mod/better-ping-display-fabric) | 1.21.11-1.2.0 | live, the test saw nothing of it | live |
| [Better Statistics Screen](https://modrinth.com/mod/better-stats) | 5.1.0+fabric-1.21.11 | live, the test saw nothing of it | live |
| [BetterF3](https://modrinth.com/mod/betterf3) | 17.0.0 | live | restart: It adds handler$bdj000$betterf3$onSetOverlayVisible to class_11633 in a way that needs a restart |
| [BetterGrassify](https://modrinth.com/mod/bettergrassify) | 1.8.7+fabric.1.21.11 | live | live |
| [Biomes O' Plenty](https://modrinth.com/mod/biomes-o-plenty) | 21.11.0.31 | live | restart: it needs glitchcore and terrablender, which is not in the game |
| [BisectHosting Server Integration Menu](https://modrinth.com/mod/bisect-mod) | 2.5.3 | live, the test saw nothing of it | live |
| [Boat Item View](https://modrinth.com/mod/boat-item-view) | 1.21.11-0.0.8-fabric | live | live |
| [Bobby](https://modrinth.com/mod/bobby) | 5.2.11.1+mc1.21.11 | live | restart: It changes how class_315 starts, and that has already happened |
| [Capes](https://modrinth.com/mod/capes) | 1.5.10+1.21.11 | live | live |
| [Cardinal Components API](https://modrinth.com/mod/cardinal-components-api) | 7.3.2 | live, the test saw nothing of it | restart: It changes how class_268.class_10743 starts, and that has already happened |
| [Carpet](https://modrinth.com/mod/carpet) | 1.4.194 | live | restart: It makes class_2297 a class_2256, which Java only allows at the start |
| [Carry On](https://modrinth.com/mod/carry-on) | 2.9.2 | live | live |
| [Chat Animation [Smooth Chat]](https://modrinth.com/mod/chatanimation) | 1.3.6+fabric-1.21.11 | live | live |
| [Chat Heads](https://modrinth.com/mod/chat-heads) | 1.3.3 | live | restart: It changes how class_11879 starts, and that has already happened |
| [Cherished Worlds](https://modrinth.com/mod/cherished-worlds) | 15.2.0+1.21.11 | live, the test saw nothing of it | live |
| [Chunky](https://modrinth.com/mod/chunky) | 1.4.55 | live, the test saw nothing of it | live |
| [CICADA](https://modrinth.com/mod/cicada) | 0.14.3+1.21.9-1.21.10 | live, the test saw nothing of it | live |
| [Cloth Config API](https://modrinth.com/mod/cloth-config) | 21.11.169+fabric | live, the test saw nothing of it | live |
| [Clumps](https://modrinth.com/mod/clumps) | 29.0.0.1 | live, the test saw nothing of it | live |
| [Collective](https://modrinth.com/mod/collective) | 1.21.11-8.32-fabric+forge+neo | live | live |
| [Comforts](https://modrinth.com/mod/comforts) | 14.0.2+1.21.11 | live | live |
| [Concurrent Chunk Management Engine (Fabric)](https://modrinth.com/mod/c2me-fabric) | 0.3.6.0.0 | restart, the game would crash without it | restart: Concurrent Chunk Management Engine has to run before the game starts |
| [Continuity](https://modrinth.com/mod/continuity) | 3.0.1-beta.1+1.21.11 | live, the test saw nothing of it | live |
| [Controlify (Controller support)](https://modrinth.com/mod/controlify) | 3.0.1+lts | live | restart: Its code for class_481 has classes inside that need a restart |
| [Controlling](https://modrinth.com/mod/controlling) | 29.0.1 | live, the test saw nothing of it | live |
| [CorgiLib](https://modrinth.com/mod/corgilib) | 1.21.11-9.0.0.1-Fabric | live | live |
| [CraftPresence](https://modrinth.com/mod/craftpresence) | 2.7.1+1.21.11-fabric | not tested: Caused by: java.lang.NullPointerException: Cannot invoke "String.startsWith(String)" because "$$0" is null | live |
| [Crash Assistant](https://modrinth.com/mod/crash-assistant) | 1.11.12 | live, the test saw nothing of it | live |
| [CreativeCore](https://modrinth.com/mod/creativecore) | 2.14.11 | live | live |
| [Cristel Lib](https://modrinth.com/mod/cristel-lib) | fabric-1.21.11-3.1.7 | live, the test saw nothing of it | live |
| [Cubes Without Borders](https://modrinth.com/mod/cubes-without-borders) | 5.0.1+1.21.11.fabric | live, the test saw nothing of it | restart: It changes how class_1041 starts, and that has already happened |
| [CustomSkinLoader](https://modrinth.com/mod/customskinloader) | 15.2-Universal | live, the test saw nothing of it | restart: It makes class_1060 a IFakeTextureManager, which Java only allows at the start |
| [Cut Through](https://modrinth.com/mod/cut-through) | 21.11.0 | live | restart: it needs puzzleslib, which is not in the game |
| [Debugify](https://modrinth.com/mod/debugify) | 1.21.11+1.2 | live | restart: It changes how class_10799 starts, and that has already happened |
| [Default Options](https://modrinth.com/mod/default-options) | 21.11.1+fabric-1.21.11 | live, the test saw nothing of it | restart: It changes how class_310 starts, and that has already happened |
| [Diagonal Fences](https://modrinth.com/mod/diagonal-fences) | 21.11.1 | live, the test saw nothing of it | restart: it needs puzzleslib, which is not in the game |
| [Distant Horizons](https://modrinth.com/mod/distanthorizons) | 3.5.0-1.21.11 | live | restart: It changes how class_155 starts, and that has already happened |
| [Do a Barrel Roll](https://modrinth.com/mod/do-a-barrel-roll) | 3.8.3+1.21.11-fabric | live | live |
| [Drippy Loading Screen](https://modrinth.com/mod/drippy-loading-screen) | 3.2.1-1.21.11-fabric | live, the test saw nothing of it | restart: It changes how class_1041 starts, and that has already happened |
| [Durability Tooltip](https://modrinth.com/mod/durability-tooltip) | 1.3.0-fabric-mc1.21.11 | live, the test saw nothing of it | live |
| [Dynamic Crosshair](https://modrinth.com/mod/dynamiccrosshair) | 9.11+1.21.11-fabric | live | live |
| [Dynamic FPS](https://modrinth.com/mod/dynamic-fps) | 3.11.6 | live | live |
| [e4mc](https://modrinth.com/mod/e4mc) | 6.2.3-fabric | live, the test saw nothing of it | restart: It changes how class_6370 starts, and that has already happened |
| [Easy Anvils](https://modrinth.com/mod/easy-anvils) | 21.11.1 | live, the test saw nothing of it | restart: it needs puzzleslib, which is not in the game |
| [Easy Magic](https://modrinth.com/mod/easy-magic) | 21.11.0 | live, the test saw nothing of it | restart: it needs puzzleslib, which is not in the game |
| [Enchantment Descriptions](https://modrinth.com/mod/enchantment-descriptions) | 21.11.2 | live, the test saw nothing of it | live |
| [EnhancedVisuals](https://modrinth.com/mod/enhancedvisuals) | 1.8.27 | live | live |
| [Entity Culling](https://modrinth.com/mod/entityculling) | 1.12.3 | live | live |
| [Essential Mod](https://modrinth.com/mod/essential) | 1.5.3 | live, the test saw nothing of it | restart: essential-loader has to run before the game starts |
| [Euphoria Patches](https://modrinth.com/mod/euphoria-patches) | 1.11.8-r5.10.1-fabric | live | live |
| [Explorer's Compass](https://modrinth.com/mod/explorers-compass) | 1.21.11-2.5.1-fabric | live | live |
| [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) | 1.14.4+kotlin.2.5.0 | restart | live |
| [Fabrishot](https://modrinth.com/mod/fabrishot) | 1.16.4 | live | live |
| [Falling Leaves](https://modrinth.com/mod/fallingleaves) | 2.0.9+1.21.11 | live | live |
| [FallingTree](https://modrinth.com/mod/fallingtree) | 1.21.11-1.21.11.3 | live, the test saw nothing of it | live |
| [FancyMenu](https://modrinth.com/mod/fancymenu) | 3.11.2-1.21.11-fabric | live | live |
| [Farmer's Delight Refabricated](https://modrinth.com/mod/farmers-delight-refabricated) | 1.21.11-3.6.16 | live | restart: It adds a value to class_5421, which only works at the start |
| [Fast IP Ping](https://modrinth.com/mod/fast-ip-ping) | v1.0.13-mc1.21.11-fabric | live, the test saw nothing of it | live |
| [FastQuit](https://modrinth.com/mod/fastquit) | 3.1.3+mc1.21.11 | live, the test saw nothing of it | live |
| [FerriteCore](https://modrinth.com/mod/ferrite-core) | 8.2.0-fabric | live, the test saw nothing of it | live |
| [First-person Model](https://modrinth.com/mod/first-person-model) | 2.8.0 | live | live |
| [Flashback](https://modrinth.com/mod/flashback) | 0.39.10 | live | restart: Java does not show the code of the game |
| [Forge Config API Port](https://modrinth.com/mod/forge-config-api-port) | 21.11.1 | live, the test saw nothing of it | live |
| [Freecam](https://modrinth.com/mod/freecam) | 1.6.1 | live | live |
| [Friends&Foes (Fabric/Quilt)](https://modrinth.com/mod/friends-and-foes) | fabric-5.0.9+mc1.21.11 | live | restart: Friends&Foes has to run before the game starts |
| [Fusion (Connected Textures)](https://modrinth.com/mod/fusion-connected-textures) | 1.3.18-fabric-mc1.21.11 | live | restart: It changes how class_310 starts, and that has already happened |
| [Fzzy Config](https://modrinth.com/mod/fzzy-config) | 0.7.7+1.21.11 | live, the test saw nothing of it | live |
| [Gamma Utils (Fullbright)](https://modrinth.com/mod/gamma-utils) | 2.5.10 | live | live |
| [Geckolib](https://modrinth.com/mod/geckolib) | 5.4.7 | live | live |
| [GlitchCore](https://modrinth.com/mod/glitchcore) | 21.11.0.4 | live | restart: It replaces field_7898 in class_1743, which Java only allows at the start |
| [I18nUpdateMod](https://modrinth.com/mod/i18nupdatemod) | 3.8.0+fabric | live, the test saw nothing of it | live |
| [Iceberg](https://modrinth.com/mod/iceberg) | 1.4.0.2 | live | live |
| [IMBlocker](https://modrinth.com/mod/imblocker-original) | 6.2.4 | live | live |
| [ImmediatelyFast](https://modrinth.com/mod/immediatelyfast) | 1.14.4+1.21.11-fabric | live | restart: It takes something away from the game, which only works from the start |
| [Immersive Aircraft](https://modrinth.com/mod/immersive-aircraft) | 1.5.2+1.21.11 | live | live |
| [Inventory Profiles Next](https://modrinth.com/mod/inventory-profiles-next) | fabric-1.21.11-2.2.6 | live | live |
| [InvMove](https://modrinth.com/mod/invmove) | 0.9.3+1.21.11-fabric | live | live |
| [Iris Shaders](https://modrinth.com/mod/iris) | 1.10.8+1.21.11-fabric | live | restart: it needs sodium, which is not in the game |
| [Item Highlighter](https://modrinth.com/mod/item-highlighter) | 1.2.0 | live, the test saw nothing of it | live |
| [Ixeris](https://modrinth.com/mod/ixeris) | 4.7.1+1.21.11-fabric | live | live |
| [Jade 🔍](https://modrinth.com/mod/jade) | 21.1.6+fabric | live | live |
| [JamLib](https://modrinth.com/mod/jamlib) | 2.0.0+1.21.11 | live, the test saw nothing of it | live |
| [JourneyMap](https://modrinth.com/mod/journeymap) | 1.21.11-6.0.0+fabric | problem: slower than 100.0 ms | live |
| [Just Enough Items (JEI)](https://modrinth.com/mod/jei) | 27.55.0.122 | live, the test saw nothing of it | live |
| [JustEnoughCharacters](https://modrinth.com/mod/justenoughcharacters) | 5.1.0 | live, the test saw nothing of it | live |
| [Konkrete](https://modrinth.com/mod/konkrete) | 1.9.18-1.21.11-fabric | live, the test saw nothing of it | live |
| [Krypton](https://modrinth.com/mod/krypton) | 0.2.10 | live | live |
| [LambDynamicLights - Dynamic Lights](https://modrinth.com/mod/lambdynamiclights) | 4.9.1+1.21.11 | live, the test saw nothing of it | restart: It changes how class_2966 starts, and that has already happened |
| [Language Reload](https://modrinth.com/mod/language-reload) | 1.7.7+1.21.11 | live | restart: Its code for class_426 has classes inside that need a restart |
| [Let Me Despawn](https://modrinth.com/mod/lmd) | 1.6.2 | live, the test saw nothing of it | live |
| [libIPN](https://modrinth.com/mod/libipn) | fabric-1.21.11-6.6.3 | live | live |
| [LibJF](https://modrinth.com/mod/libjf) | 3.19.12 | problem: voicechat: [voicechat] Failed to start microphone thread \| de.maxhenkel.voicechat.voice.client.MicrophoneException: java.lang.IllegalArgumentException: No line | restart: LibJF Base has to run before the game starts |
| [Litematica](https://modrinth.com/mod/litematica) | 0.26.17 | live | restart: it needs malilib, which is not in the game |
| [Lithium](https://modrinth.com/mod/lithium) | mc1.21.11-0.21.4-fabric | restart, the game would crash without it | restart: Its code for class_6563 has classes inside that need a restart |
| [Lithostitched](https://modrinth.com/mod/lithostitched) | 1.7.2-fabric-21.11 | live | restart: It changes how class_8197 starts, and that has already happened |
| [Lootr](https://modrinth.com/mod/lootr) | 1.21.11-1.20.34.104 | live, the test saw nothing of it | live |
| [Macaw's Windows](https://modrinth.com/mod/macaws-windows) | 2.4.2 | live, the test saw nothing of it | live |
| [Main Menu Credits](https://modrinth.com/mod/main-menu-credits) | 1.2.0 | live, the test saw nothing of it | live |
| [Make Bubbles Pop](https://modrinth.com/mod/make_bubbles_pop) | 0.3.2-fabric | live, the test saw nothing of it | restart: It gives class_3708 its own finalize, which Java only allows at the start |
| [MaLiLib](https://modrinth.com/mod/malilib) | 0.27.21 | live | restart: It sorts things by IEntityOwnedInventory, which Java only allows after a restart |
| [Melody](https://modrinth.com/mod/melody) | 1.0.15-1.21.11-fabric | live, the test saw nothing of it | live |
| [MezzConfig](https://modrinth.com/mod/mezzconfig) | 0.7.6 | live, the test saw nothing of it | live |
| [MidnightLib](https://modrinth.com/mod/midnightlib) | 1.10.1+1.21.11-fabric | live, the test saw nothing of it | live |
| [Mod Menu](https://modrinth.com/mod/modmenu) | 17.0.1 | live, the test saw nothing of it | live |
| [Modder Name Lib](https://modrinth.com/mod/modder-name-lib) | 2026.08.31-fabric-1.21.11 | live, the test saw nothing of it | live |
| [ModernFix-mVUS](https://modrinth.com/mod/modernfix-mvus) | 5.26.3-build.2 | live | restart: ModernFix has to run before the game starts |
| [More Chat History](https://modrinth.com/mod/morechathistory) | 1.3.1 | live, the test saw nothing of it | live |
| [More Culling](https://modrinth.com/mod/moreculling) | 1.6.2 | live | restart: It changes how class_793 starts, and that has already happened |
| [Mouse Tweaks](https://modrinth.com/mod/mouse-tweaks) | 1.21.11-2.30-fabric | live, the test saw nothing of it | live |
| [MRU](https://modrinth.com/mod/mru) | 1.0.26+edge+1.21.11-fabric | live, the test saw nothing of it | live |
| [Nature's Compass](https://modrinth.com/mod/natures-compass) | 1.21.11-2.5.0-fabric | live | live |
| [No Chat Reports](https://modrinth.com/mod/no-chat-reports) | Fabric-MC1.21.11-v2.18.3 | live | live |
| [Not Enough Animations](https://modrinth.com/mod/not-enough-animations) | 1.12.8 | live | live |
| [Not Enough Crashes](https://modrinth.com/mod/notenoughcrashes) | 4.4.9+1.21.11-fabric | live | restart: It changes how class_310 starts, and that has already happened |
| [Nuit](https://modrinth.com/mod/nuit) | mc1.21.11-1.0.0+fabric | live | live |
| [Oh The Biomes We've Gone](https://modrinth.com/mod/oh-the-biomes-weve-gone) | 4.4.3-Fabric | live, the test saw nothing of it | restart: it needs terrablender, which is not in the game |
| [Oh The Trees You'll Grow](https://modrinth.com/mod/oh-the-trees-youll-grow) | 1.21.11-9.1.3-Fabric | live | live |
| [Open Parties and Claims](https://modrinth.com/mod/open-parties-and-claims) | fabric-1.21.11-0.34.1 | live | live |
| [OptiGUI](https://modrinth.com/mod/optigui) | 2.3.0-beta.10+1.21.9 | live | live |
| [oωo (owo-lib)](https://modrinth.com/mod/owo-lib) | 0.13.0+1.21.11 | live | live |
| [Packet Fixer](https://modrinth.com/mod/packet-fixer) | 3.3.5 | live | live |
| [Paginated Advancements & Custom Frames](https://modrinth.com/mod/paginatedadvancements) | 2.8.0+1.21.11 | not tested: - Install cloth-config, any version. | restart: it needs cloth-config, which is not in the game |
| [Particle Core](https://modrinth.com/mod/particle-core) | 0.3.2+1.21.11 | live | restart: It changes how class_702 starts, and that has already happened |
| [Particle Rain](https://modrinth.com/mod/particle-rain) | v4.0.5+1.21.11-fabric | live | live |
| [Physics Mod](https://modrinth.com/mod/physicsmod) | 3.1.41 | live | live |
| [Pick Up Notifier](https://modrinth.com/mod/pick-up-notifier) | 21.11.0 | live, the test saw nothing of it | restart: it needs puzzleslib, which is not in the game |
| [Ping Wheel](https://modrinth.com/mod/ping-wheel) | 1.13.1 | live | live |
| [Player Animation Library](https://modrinth.com/mod/player-animation-library) | 1.1.13 | live | live |
| [Polytone](https://modrinth.com/mod/polytone) | 1.21.11-6.6.0 | live | restart: It changes how class_5944 starts, and that has already happened |
| [Presence Footsteps](https://modrinth.com/mod/presence-footsteps) | 1.12.4+1.21.11 | live, the test saw nothing of it | live |
| [Prickle](https://modrinth.com/mod/prickle) | 21.11.1 | live, the test saw nothing of it | live |
| [Prism](https://modrinth.com/mod/prism-lib) | 1.1.0 | live | live |
| [Puzzle](https://modrinth.com/mod/puzzle) | 2.3.0+1.21.11-fabric | live, the test saw nothing of it | live |
| [Puzzles Lib](https://modrinth.com/mod/puzzles-lib) | 21.11.13 | live | restart: It replaces field_61557 in class_11631, which Java only allows at the start |
| [Rebind Narrator](https://modrinth.com/mod/rebind-narrator) | 2026.08.31-fabric-1.21.11 | live, the test saw nothing of it | live |
| [Reese's Sodium Options](https://modrinth.com/mod/reeses-sodium-options) | mc1.21.11-2.2.9+fabric | live, the test saw nothing of it | restart: it needs sodium, which is not in the game |
| [Remove Reloading Screen](https://modrinth.com/mod/rrls) | 5.1.15+mc1.21.11-fabric | live | live |
| [ReplayMod](https://modrinth.com/mod/replaymod) | 1.21.11-2.6.28 | live | restart: Replay Mod has to run before the game starts |
| [Resource Pack Overrides](https://modrinth.com/mod/resource-pack-overrides) | 21.11.1 | live, the test saw nothing of it | live |
| [Resourceful Config](https://modrinth.com/mod/resourceful-config) | 3.11.3 | live, the test saw nothing of it | live |
| [Resourceful Lib](https://modrinth.com/mod/resourceful-lib) | 3.11.1 | live | live |
| [Resourcify](https://modrinth.com/mod/resourcify) | 1.8.8 | live | live |
| [Respackopts](https://modrinth.com/mod/respackopts) | 4.14.3 | live, the test saw nothing of it | restart: it needs libjf-base and libjf-config-core-v2 and libjf-data-manipulation-v0, which is not in the game |
| [Rhino](https://modrinth.com/mod/rhino) | 2101.2.7-build.81+Rhino-1.21 | live, the test saw nothing of it | live |
| [Roughly Enough Items (REI)](https://modrinth.com/mod/rei) | 21.11.816+fabric | live, the test saw nothing of it | restart: it needs architectury, which is not in the game |
| [ScalableLux](https://modrinth.com/mod/scalablelux) | 0.1.6+fabric.c25518a | restart, the game would crash without it | restart: It takes something away from the game, which only works from the start |
| [Searchables](https://modrinth.com/mod/searchables) | 1.0.4 | live, the test saw nothing of it | live |
| [ShatterLib \| OctoLib](https://modrinth.com/mod/shatterbyte-lib) | 0.6.0.9 | live | restart: it needs architectury, which is not in the game |
| [Shoulder Surfing Reloaded](https://modrinth.com/mod/shoulder-surfing-reloaded) | 1.21.11-5.4.1+fabric | live | live |
| [Shulker Box Tooltip](https://modrinth.com/mod/shulkerboxtooltip) | 5.2.16+1.21.11-fabric | live, the test saw nothing of it | live |
| [Simple Voice Chat](https://modrinth.com/mod/simple-voice-chat) | fabric-1.21.11-2.6.22 | live | live |
| [Skyboxify](https://modrinth.com/mod/skyboxify) | 3.6.1 | live | live |
| [Smooth Scrolling](https://modrinth.com/mod/smooth-scroll) | 2.6.7 | live, 2 of 42 hooks stay | restart: It gives class_7528 its own method_47399, which Java only allows at the start |
| [Sodium](https://modrinth.com/mod/sodium) | mc1.21.11-0.8.15-fabric | live | restart: Sodium has to run before the game starts |
| [Sodium Extra](https://modrinth.com/mod/sodium-extra) | mc1.21.11-0.9.6+fabric | not tested: - Replace mod 'Fabric Loader' (fabricloader) 0.19.5 with version 0.20.1 or later. | restart: it needs sodium, which is not in the game |
| [Sodium Shadowy Path Blocks (SSPB)](https://modrinth.com/mod/sodium-shadowy-path-blocks) | 6.0.1-fabric | live, the test saw nothing of it | restart: it needs sodium, which is not in the game |
| [Sound Physics Remastered](https://modrinth.com/mod/sound-physics-remastered) | fabric-1.21.11-1.5.5 | live | live |
| [Sounds](https://modrinth.com/mod/sound) | 2.4.23+1.21.11-fabric | live | live |
| [spark](https://modrinth.com/mod/spark) | 1.10.170-fabric | live, the test saw nothing of it | live |
| [Subtle Effects](https://modrinth.com/mod/subtle-effects) | 1.14.0 | live | restart: It changes how class_638 starts, and that has already happened |
| [SuperMartijn642's Config Lib](https://modrinth.com/mod/supermartijn642s-config-lib) | 1.1.8-fabric-mc1.21.11 | live, the test saw nothing of it | live |
| [SuperMartijn642's Core Lib](https://modrinth.com/mod/supermartijn642s-core-lib) | 1.1.29-fabric-mc1.21.11 | live | restart: SuperMartijn642's Core Lib has to run before the game starts |
| [TCDCommons API](https://modrinth.com/mod/tcdcommons) | 5.1.0+fabric-1.21.11 | live | live |
| [Tectonic](https://modrinth.com/mod/tectonic) | 3.0.19 | not tested: - Install lithostitched, version 1.4.11 or later. | restart: it needs lithostitched, which is not in the game |
| [TerraBlender](https://modrinth.com/mod/terrablender) | 21.11.0.0 | live, the test saw nothing of it | restart: It makes class_6544.class_6547 a Cloneable, which Java only allows at the start |
| [Text Placeholder API](https://modrinth.com/mod/placeholder-api) | 2.8.2+1.21.10 | live, the test saw nothing of it | restart: Placeholder API 2.8.2+1.21.10 is running already |
| [Tom's Simple Storage Mod](https://modrinth.com/mod/toms-storage) | 1.21.11-2.8.0-fabric | live, the test saw nothing of it | live |
| [Towns and Towers](https://modrinth.com/mod/towns-and-towers) | 1.13.9 | live, the test saw nothing of it | live |
| [Traveler's Backpack](https://modrinth.com/mod/travelersbackpack) | 1.21.11-10.11.12 | live | live |
| [ukulib](https://modrinth.com/mod/ukulib) | 1.10.2+1.21.11 | live | live |
| [UniLib](https://modrinth.com/mod/unilib) | 1.2.1+1.21.11-fabric | live, the test saw nothing of it | live |
| [VeinMiner](https://modrinth.com/mod/veinminer) | 2.14.1 | live, the test saw nothing of it | live |
| [VeinMiner Hotkey](https://modrinth.com/mod/veinminer-client) | 2.14.1 | live | live |
| [Very Many Players (Fabric)](https://modrinth.com/mod/vmp-fabric) | 0.2.0+beta.7.228+1.21.11 | restart, the game would crash without it | restart: It changes how class_310 starts, and that has already happened |
| [Villager Names](https://modrinth.com/mod/villager-names-serilum) | 1.21.11-8.5-fabric+forge+neo | live, the test saw nothing of it | live |
| [Visual Workbench](https://modrinth.com/mod/visual-workbench) | 21.11.1 | live, the test saw nothing of it | restart: it needs puzzleslib, which is not in the game |
| [Visuality](https://modrinth.com/mod/visuality) | 0.7.13+1.21.11 | live | live |
| [Wavey Capes](https://modrinth.com/mod/wavey-capes) | 1.11.4 | live | live |
| [Waystones](https://modrinth.com/mod/waystones) | 21.11.9+fabric-1.21.11 | live, the test saw nothing of it | live |
| [Xaero's Minimap](https://modrinth.com/mod/xaeros-minimap) | fabric-1.21.11-26.6.2 | live | live |
| [Xaero's World Map](https://modrinth.com/mod/xaeros-world-map) | fabric-1.21.11-1.47.2 | live | live |
| [XaeroPlus](https://modrinth.com/mod/xaeroplus) | 2.37.4+fabric-1.21.11 | live | restart: Its code for GuiMap has classes inside that need a restart |
| [Yeetus Experimentus](https://modrinth.com/mod/yeetus-experimentus) | 87.0.0 | live, the test saw nothing of it | live |
| [YetAnotherConfigLib (YACL)](https://modrinth.com/mod/yacl) | 3.8.2+1.21.11-fabric | live, the test saw nothing of it | live |
| [Your Options Shall Be Respected (YOSBR)](https://modrinth.com/mod/yosbr) | 0.1.2 | live, the test saw nothing of it | live |
| [Zoomify (Zoom)](https://modrinth.com/mod/zoomify) | 2.15.2+1.21.11 | live | live |
