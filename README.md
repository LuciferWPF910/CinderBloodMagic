# Cinder Blood Magic

[![Play CinderRPG](https://img.shields.io/badge/play-CinderRPG-e5484d?style=flat-square&labelColor=1a1424)](https://www.technicpack.net/modpack/everything-magic-reborn.1494571)
[![Discord](https://img.shields.io/badge/discord-join-6fe0a8?style=flat-square&labelColor=1a1424)](https://discord.gg/TPnkWRd)
[![Wiki](https://img.shields.io/badge/wiki-CinderRPG-f6c56b?style=flat-square&labelColor=1a1424)](https://wiki.bighatstudios.com)
[![Store](https://img.shields.io/badge/store-bighatstudios.com-a46bff?style=flat-square&labelColor=1a1424)](https://store.bighatstudios.com)
[![Minecraft 1.12.2](https://img.shields.io/badge/Minecraft-1.12.2-c9b6ff?style=flat-square&labelColor=1a1424)](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.12.2.html)

**This is the version of Blood Magic made for [CinderRPG](https://www.technicpack.net/modpack/everything-magic-reborn.1494571)**, a modded Minecraft 1.12.2 RPG by BigHat Studios. It is a fork of [Blood Magic: Alchemical Wizardry](https://github.com/WayofTime/BloodMagic) by WayofTime and TehNut, changed to suit Cinder's combat, balance and server.

Not playing CinderRPG? You probably want the [original mod](https://www.curseforge.com/minecraft/mc-mods/blood-magic) instead.

![Last updated, version, number of updates, files and lines changed](https://raw.githubusercontent.com/LuciferWPF910/CinderBloodMagic/readme-stats/status.svg)

## What is different

| | Original | Cinder |
|---|---|---|
| **Sacrificial Dagger** | One cut per click | A timing line. Click as it crosses the mark for more blood, or hold for a plain, steady cut |
| **Soul Fray** | Cuts the blood you give to a tenth, and milk cures it | Stops the dagger completely, and milk does not cure it |
| **Feathered Knife, Lava, Regeneration and Well of Suffering rituals** | Always run | Pause while the server is below 16 TPS |
| **How often they run** | Feathered Knife 20 ticks, Lava 1, Regeneration 50 | Feathered Knife 40 ticks, Lava 5, Regeneration 100 |

**Blood from a cut.** Every cut takes 4 hearts, so only your timing changes what you get:

| Held | Missed the mark | On the mark | On the gold |
|:---:|:---:|:---:|:---:|
| x1 | x0.5 | x1.25 | x2 |

These are the defaults. They can be changed in the `sacrifice` section of the Blood Magic config, and `timedCut=false` brings the original dagger back. The config must match on the client and the server.

## Progress

![Progress: what is done, in testing and planned](https://raw.githubusercontent.com/LuciferWPF910/CinderBloodMagic/readme-stats/progress.svg)

![Calendar of updates over the last year](https://raw.githubusercontent.com/LuciferWPF910/CinderBloodMagic/readme-stats/calendar.svg)

![Latest updates, and lines changed by area](https://raw.githubusercontent.com/LuciferWPF910/CinderBloodMagic/readme-stats/recent.svg)

<sub>Drawn from this repository's history after every push. Only changes made since the fork are counted.</sub>

## Bugs and questions

Report problems on the [CinderRPG Discord](https://discord.gg/TPnkWRd). Known bugs are listed on the [Cinder issue tracker](https://github.com/LuciferWPF910/Cinder-IssueTracker).

Please do not report problems with this version to the original Blood Magic team. They did not make these changes and cannot support them.

## Building

You need a Java 8 JDK.

1. Clone this repository and stay on the `1.12` branch.
2. Run `gradlew build` in its folder.
3. The mod is in `build/libs`. Use the jar without `api`, `sources` or `javadoc` in its name.

The mod also needs [Guide-API](https://www.curseforge.com/minecraft/mc-mods/guide-api) to run. The mod id is still `bloodmagic`, so use this in place of the original, not next to it.

## Credits

| | |
|---|---|
| **Original mod** | [WayofTime](https://github.com/WayofTime) and TehNut, with everyone who has [contributed to Blood Magic](https://github.com/WayofTime/BloodMagic/graphs/contributors) |
| **Cinder fork** | [BigCatLuci](https://github.com/LuciferWPF910) (Aka Lucifer_WPF), BigHat Studios |
| **Armour texture** | Pahimar, from Equivalent Exchange 2, used in the original with [his permission](https://twitter.com/Pahimar/status/453590600689139712) |

Enjoying the mod itself? Support its author on [Patreon](https://www.patreon.com/BloodMagic).

## Licence

Blood Magic: Alchemical Wizardry by WayofTime is licensed under the [Creative Commons Attribution 4.0 International License](https://creativecommons.org/licenses/by/4.0/). This is a modified version; the changes are listed above and in the [commit history](https://github.com/LuciferWPF910/CinderBloodMagic/commits/1.12). See [LICENSE](LICENSE) for the full text.
