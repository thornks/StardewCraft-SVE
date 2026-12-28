# StardewCraftSVE

StardewCraftSVE is a non-commercial fan addon that adapts selected content and gameplay from Stardew Valley Expanded for [StarfieldPastoral (StardewCraft)](https://github.com/ChangQingElysium/Starfield-Pastoral) on NeoForge.

This is an independent compatibility project. It is not an official Stardew Valley Expanded project and is not affiliated with FlashShifter or the Stardew Valley Expanded team.

## Current Status

The addon is in active development. Its current focus is integrating non-map SVE content with StardewCraft's public data and gameplay systems while keeping behavior close to Stardew Valley Expanded.

It does not currently recreate the SVE world map or the complete SVE NPC, dialogue, event, and story experience.

## Platform

- Project name: StardewCraftSVE
- Minecraft 1.21.1
- NeoForge 21.1.217 or later
- Java 21
- Addon version: 0.2.6
- Mod id: `stardewcraftsve`
- Required StardewCraft version: 0.7.1 minimum (tested with 0.7.1; newer builds are not pinned or guaranteed)

## Implemented or In-Progress Systems

- SVE items and shared StardewCraft metadata, quality, collection, museum, shop, and acquisition integration;
- crops, seasonal forage, artifact spots, cooking content, and community center bundles;
- fish, location and season rules, fish roe, fish ponds, and JEI fishing information;
- artisan machines including the butter churner and yarn spooler;
- pear, nectarine, and persimmon fruit trees, plus fir and birch trees and their growth stages;
- goose and camel farm animals, animal products, purchasing, incubation, and management integration;
- StardewCraft collection-page and mail content integration;
- JEI and Jade compatibility for supported SVE content.

## StardewCraft 0.7.1 integration

- Farm members share their owner's standard or hard Community Center selection. At the abandoned JojaMart, donate six of seven items: the extra option is a Shark on standard or a Shiny Lunaloo on hard. Hard doubles the original six quantities. StardewCraft's remixed selection takes precedence.
- Fishing uses the host's location, condition and display providers, including Ginger Island ocean rules. Locations on unported SVE maps remain informational only.
- Seasonal growth uses the settlement date. SVE island crops use the active farm's own west field; trees keep dimension-specific positions and never request chunks just to grow.
- All 12 crops use StardewCraft's 3D crop renderer with stage-specific outlines. Cucumber, salal berry, Joja berry and slime berry have a separate post-harvest appearance. Normal builds use the baked resources; Blockbench and Node.js are not required.
- Marnie charges 12,000g for geese and 24,000g for camels. Only ordinary goose eggs hatch.
- The host JEI archive includes SVE crops, fishing, pond outputs, gifts and machine pages. Roe keeps the source fish for recipe and usage lookups. Press R on an SVE forageable or artifact-spot find to see its locations, seasonal shares and local dig rules.
- SVE materials work with the host's six dye pots and sewing machines. The JEI overview shows the correct pot, clothing dye and strength, and whether the material works with cloth. Enabling archive spoilers reveals single-result recipes. Color, strength and special recipe tags come from SVE; recipe priority and clothing outputs follow StardewCraft.
- Custom machine recipes and production profiles should target `stardewcraftsve:butter_churner` and `stardewcraftsve:yarn_spooler`. These are also the existing block entity IDs. Default durations are 60 and 120 in-game minutes, respectively.

## Requirements

- [StarfieldPastoral (StardewCraft)](https://github.com/ChangQingElysium/Starfield-Pastoral) 0.7.1
- JEI (optional; compiled against 19.32.0.358, also tested with 19.27.0.340)
- Jade 15.10.5 (optional; block information)

## Repository Scope

This repository contains the addon project itself:

- Java source and gameplay resources under `src`;
- Gradle build files and wrapper files;
- essential repository metadata.

Third-party dependency JARs, extracted reference material, decompiled sources, scratch assets, logs, and temporary development files are not intended for redistribution through this repository.

## Development

JEI and Jade are resolved at their pinned public Maven versions. For local development, place the official `stardewcraft-0.7.1.jar` in the parent directory. Its SHA-256 is verified before compilation. A StardewCraft JAR built from the pinned source commit can be selected with `-Pstardewcraft_jar=<path>` or the `STARDEWCRAFT_JAR` environment variable.

Common validation commands:

```powershell
.\gradlew.bat check --no-daemon
.\gradlew.bat build --no-daemon
.\gradlew.bat clean releaseBundle --no-daemon
```

The built addon is written to `build/libs/stardewcraftsve-0.2.6.jar`.
The verified release bundle and checksums are written to `build/release`. See [docs/RELEASING.md](docs/RELEASING.md) for the tag-driven GitHub release process and reproducibility guarantees.

## Credits and Asset Notice

- Stardew Valley Expanded was created by FlashShifter and the Stardew Valley Expanded team.
- StarfieldPastoral (StardewCraft) was created by ChangQingElysium and its contributors.

This repository is maintained as a non-commercial fan project. Stardew Valley, Stardew Valley Expanded, and other third-party assets remain the property of their respective rightsholders and are not relicensed by this repository.
