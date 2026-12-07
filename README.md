# JerinexPvPAI

Original Fabric PvP bot mod for Minecraft **1.21.11**.

## Requirements

- Java 21 JDK
- Gradle 9.x (CI uses the Gradle setup action)
- Minecraft 1.21.11
- Fabric Loader 0.18.1+
- Fabric API 0.141.1+1.21.11

## Build

```bash
gradle build
```

The remapped mod JAR is created in `build/libs/`.

## Current Stage

Stage 1: project foundation.

- Fabric mod metadata and common initializer
- `/bot` root command and `/bot help`
- Java 21 / Gradle / Fabric Loom build configuration
- GitHub Actions build workflow

Bot spawning and AI are intentionally not implemented yet. They will be added in later stages with separate classes and tests.

## Design rules

- One Fabric mod, not a Paper/Bukkit plugin.
- Supports client and dedicated-server environments.
- Keep client-only code separate from common/server-safe code.
- Split features into focused classes; avoid giant all-in-one Java files.
- Do not mark a feature complete until it has been built and tested in-game.
