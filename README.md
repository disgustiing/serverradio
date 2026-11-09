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
.\gradlew.bat build serverJar clientJar
```

This produces two ready-to-use jars in `build\libs\`:

| File | Where to put it |
|---|---|
| `serverradio-<версия>-client.jar` | В папку `mods` игры **каждому игроку** (клиент качает и играет треки своим yt-dlp) |
| `serverradio-<версия>-server.jar` | В папку `mods` **сервера** (сервер — только координатор очереди) |

 Остальные jar'ы в `build\libs\` (`-dev`, `-dev-preshadow`, `-sources`, базовый без суффикса) — служебные, игрокам и на сервер их не класть.

To start the development client:

```powershell
.\gradlew.bat runClient
```

The repository currently specifies Java 25 for the Gradle daemon (`gradle/gradle-daemon-jvm.properties`). Gradle may download the configured toolchain if it is not installed locally.

## Validation status

Latest verified state (Windows, dev environment): `build serverJar clientJar` — BUILD SUCCESSFUL, and `runServer` reaches `Done`. First launch in a fresh checkout may require accepting the EULA: set `eula=true` in `run\server\eula.txt`.
