# Putin Radio (Forge 1.7.10)

[Русская версия](README.md)

Russian radio for a 1.7.10 server: tracks from YouTube are heard by the whole server, not just by you. The mod entry point is `com.example.serverradio.PutinRadio` (mod id `serverradio`).

## How it works

- **The server only coordinates.** It keeps the queue, hands out permissions and broadcasts "what is playing and from which second". No yt-dlp, no HTTP, no ports.
- **Every client downloads the track itself** with its local yt-dlp and ffmpeg into the `.minecraft\serverradio-cache` cache and plays it through JLayer (shaded into the client jar).
- Sync is based on server time (`YtStart.zeroWallMs`); clock drift is corrected every ~10 s, and on a desync above 3 s the player jumps to the authoritative position.
- Separate jars for the client and the server, see the table below.

## Building

In the project folder (Windows):

```powershell
.\gradlew.bat build serverJar clientJar
```

After the build `build\libs\` holds two ready jars:

| File | Where to put it |
|---|---|
| `serverradio-<version>-client.jar` | The game's `mods` folder of **every player** |
| `serverradio-<version>-server.jar` | The **server's** `mods` folder |

The other jars (`-dev`, `-dev-preshadow`, `-sources` and the base one without a suffix) are auxiliary, do not put them into `mods`.

The first run without distributing jars is meant to see how everything lives in dev mode:

```powershell
.\gradlew.bat runServer   # server
.\gradlew.bat runClient   # client
```

On a fresh copy the server asks you to accept the EULA: write `eula=true` into `run\server\eula.txt`.

The build uses Java 25 for the Gradle daemon (set in `gradle/gradle-daemon-jvm.properties`); if the toolchain is missing locally, Gradle downloads it itself.

## Client tools (yt-dlp / ffmpeg)

Downloading and playing tracks happens on each player's own machine, so everyone needs yt-dlp and ffmpeg.

- The mod checks for them and can install them. A click on the tools row in the radio window reveals the **Install** button (about 200 MB).
- If you already have yt-dlp and ffmpeg (for example in PATH), the mod finds them. A line at the bottom of the window says the tools are in place and offers a click to check, while the Install button just re-checks without downloading anything.
- Paths can be set by hand in `config/serverradio.properties` (the `ytdlp` and `ffmpeg` options).

## In game

- **INSERT** opens the radio window, **HOME** hides and shows the HUD.
- Paste a YouTube link into the window field and the track goes into the queue. The metadata (title, artist, length) is fetched by the player's own yt-dlp and sent to the server.
- The cache is cleaned once an hour (files younger than an hour are left alone; a playing or downloading file is protected from cleaning).
- Permissions to manage the radio are handed out with commands: `/paxan [player]` makes someone a paxan (or shows the list), `/lox <player>` takes the rights away.

## Repository structure

| Path | What is there |
|---|---|
| `src/main/java/com/example/serverradio/` | the current 1.7.10 Forge implementation |
| `src/main/resources/mcmod.info` | mod metadata |
| `legacy/fabric-1.20/` | archived Fabric version, excluded from the build |
| `legacy/template/` | unused GTNH template classes, excluded from the build |

The project follows the GTNewHorizons convention for Minecraft 1.7.10 and Forge 10.13.4.1614.

## Verification status

The last check ran on Windows in a dev environment. `build serverJar clientJar` returned BUILD SUCCESSFUL, `runServer` reaches "Done".
