# JerinexPvPAI

A Fabric 1.21.11 compatibility package for **Stepan1411's PvP Bot v0.0.15**, bundled as a nested Fabric mod, with Jerinex branding and the preferred `/bot` command alias.

## Included upstream features

The upstream mod provides the complete bot system: spawning and mass spawning, combat AI, sword/axe/bow/crossbow/mace combat, crystal PvP, anchor PvP, shields, potions, food, totems, automatic equipment, navigation, factions, kits, paths, settings, and bot persistence.

## Commands

Use `/bot` as the alias for the complete upstream `/pvpbot` command tree. The original `/pvpbot` command remains available too.

Examples:
- `/bot spawn`
- `/bot spawn <name>`
- `/bot bot-management list`
- `/bot bot-management attack <bot> <target>`
- `/bot settings`
- `/bot faction`
- `/bot kit`
- `/bot path`

Refer to the [upstream command documentation](https://github.com/Stepan1411/pvp-bot-fabric/wiki) for the complete command list.

## Requirements

- Minecraft Java 1.21.11
- Java 21
- Fabric Loader 0.18.4+
- Fabric API 0.141.3+1.21.11
- HeroBot (required by the upstream PvP Bot mod)

The upstream v0.0.15 jar is downloaded during the GitHub Actions build and packaged inside JerinexPvPAI as a nested Fabric mod. You install the resulting JerinexPvPAI jar plus HeroBot; you do not need to install the upstream PvP Bot jar separately.

## Attribution and license

The bundled PvP Bot v0.0.15 is by **Stepan1411** and its source repository includes the [Unlicense](https://unlicense.org/). Its original mod metadata and license are retained inside the nested jar. JerinexPvPAI adds the command compatibility layer and packaging.

Upstream: https://github.com/Stepan1411/pvp-bot-fabric
