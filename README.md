# Putin Radio — Forge 1.7.10

Minecraft Forge mod for 1.7.10. The active mod entry point is `com.example.serverradio.PutinRadio` (mod id `serverradio`).

## Current project layout

- `src/main/java/com/example/serverradio/` — active Forge 1.7.10 implementation.
- `src/main/resources/mcmod.info` — Forge mod metadata.
- `legacy/fabric-1.20/` — archived Fabric implementation; intentionally excluded from Gradle source roots.
- `legacy/template/` — unused GTNH example-mod classes; intentionally excluded from Gradle source roots.

The project uses the GTNewHorizons convention build and targets Minecraft 1.7.10 / Forge 10.13.4.1614. The MP3 decoder dependency (JLayer) is shaded into the mod jar via `dependencies.gradle`.

## Build on Windows

From the project directory, run:

```powershell
.\gradlew.bat build
```

To start the development client:

```powershell
.\gradlew.bat runClient
```

The repository currently specifies Java 25 for the Gradle daemon (`gradle/gradle-daemon-jvm.properties`). Gradle may download the configured toolchain if it is not installed locally.

## Validation status

The Fabric-only classes and metadata have been moved out of active source/resource roots, and the unused template mod entry point has been archived. A full Gradle compile has **not yet been verified** in the current environment because the Gradle distribution and Minecraft/Forge dependencies are not available here. Run the build on the development PC and share the first compiler error block if one remains.
