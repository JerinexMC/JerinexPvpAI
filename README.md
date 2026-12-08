# JerinexPvPAI

Editable Fabric 1.21.11 source port based on Stepan1411's PvP Bot v0.0.15.

## Commands
- /bot ... — Jerinex command root.
- /pvpbot ... — original upstream command root.

## Included source
Upstream main and client Java sources are copied into this repository, not hidden in a nested JAR. Combat, crystal PvP, anchor PvP, equipment, settings, navigation, factions, networking, statistics, and the full command implementation are directly editable.

## Requirements
- Minecraft 1.21.11
- Fabric Loader 0.18.4+
- Fabric API 0.141.3+
- HeroBot

## Attribution
PvP Bot source is from https://github.com/Stepan1411/pvp-bot-fabric, tag v0.0.15, by Stepan1411. The upstream LICENSE file is included as LICENSE_STEPAN1411. Jerinex compatibility changes and the /bot command alias are maintained in this repository.


## Integrated BotRinex combat controller

The BotRinex LT4 controller is compiled with Mojang mappings in its own Gradle subproject, remapped to intermediary names, and merged into the final JerinexPvPAI jar. The distributed mod remains a single jar.

Client-side controls use the separate `/botrinex` root so they do not overwrite the existing `/bot` or `/pvpbot` commands:
- `/botrinex name <botname>`
- `/botrinex list`
- `/botrinex enable all`
- `/botrinex setting <setting> true|false`

The controller defaults to aggressive strafing, jump resets, cobweb pressure, head-webbing, and related utility behaviors. Server-side melee hit-select is handled by the core AI. It intentionally does not issue `/player <bot> attack` toggles or automatic backward movement.
