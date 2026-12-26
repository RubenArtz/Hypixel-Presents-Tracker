# Hypixel Presents Tracker

![](images/tracker.png)

![](images/curseforge.png)
CurseForge - [Hypixel Presents Tracker](https://www.curseforge.com/minecraft/mc-mods/hypixel-presents-tracker)

A Fabric client mod for Minecraft Java 26.3 that detects heads and skulls, recognizes Hypixel
presents by their skin texture and guides you to collect them. It draws a 3D box and a number over
every pending gift, highlights the nearest one and shows on the HUD how many are left and which one
to visit first.

It is a **client-only** mod (`environment: client`): it is not installed on the server and it does
not modify blocks, entities or packets.

## Disclaimer

This is an unofficial fan-made mod. It is not affiliated with, endorsed by or supported by Hypixel,
Mojang or Microsoft.

**You are responsible for how you use it.** Using client mods may violate the rules of a server (Hypixel included) and
can lead to warnings, temporary bans or permanent bans. The authors are not
responsible for any sanction, account loss, item loss or damage resulting from using this mod. Use
it at your own risk and check the server rules first.

The software is provided "as is", without warranty of any kind, under the terms of the included
license.

## Features

- **Head detection**: any `AbstractSkullBlock` (`player_head`, `player_wall_head`,
  `skeleton_skull`, `skeleton_wall_skull`, `wither_skeleton_*`, `zombie_*`, `creeper_*`,
  `piglin_*`, `dragon_*` and custom-texture heads from mods or resource packs).
- **Unique identification**: every head is identified by map + coordinates (X, Y, Z). Re-detecting
  an already registered head refreshes its metadata (texture, profile, box) but never creates a
  duplicate or changes its state.
- **Only real gifts**: a normal head is not stored just because it was detected. It is registered
  when its texture matches a known gift pattern (blue box). Legacy blank records (`LOCALIZED`) are
  kept in the file but stay hidden, uncounted and unnumbered.
- **Texture detection**: the skin texture is obtained by decoding the profile's base64
  `textures` property and extracting the hash from its URL (`textureId`). The two Hypixel present
  textures are hardcoded in `GiftSignatures` (`TEXTURE_GREEN_PRESENT` and
  `TEXTURE_RED_PRESENT`) and are written to `gift-textures.json` when that file does not exist.
  After that, `gift-textures.json` is the source of truth: it accepts a hash, a `/texture/...`
  URL or the full base64 value and is normalized on load.
- **Collector mode** (the only gameplay mode):
    - Only confirmed gifts (`FOUND`) that have not been collected yet are drawn, with a stable
      identifier above each box.
    - The nearest gift is highlighted in gold with a much thicker box and a 4.5× bigger number;
      the rest use cyan numbers so they stay readable against the sky and bright textures.
    - **Left click** on a confirmed gift → marks it as collected: it stays `FOUND` but stops being
      numbered and drawn, and the others keep their number.
    - **Block GPS arrow**: a hologram of solid cubes in front of the view (centered, just below the
      crosshair) points at the nearest pending gift and turns with you, so you can follow it even
      when the gift is behind you. It animates with a flowing glow and a soft bob.
- **HUD** toggleable: `Confirmed`, `Collected`, `Left to collect`, `Progress`,
  `Global goal (Lobby → modes): ||||… N / 95` and `Go first to #K (D m away)` with the coordinates
  of the nearest target.
- **Persistence**: autosave, immediate save after every action, atomic writes, periodic backups,
  recovery after an unexpected shutdown and records separated per map.
- **Update notifications**: at startup the mod compares its bundled `version.txt` with the
  `version.txt` published on the `main` branch of GitHub and, 10 seconds after entering any server,
  shows a chat notification when a newer version is available.
- **Multi-language**: UI text in English (`en_us`) and every Spanish variant (`es_es`, `es_mx`,
  `es_ar`, `es_cl`, `es_ec`, `es_uy`, `es_ve`). Any other language falls back to English.

## Requirements

### To play

| Component      | Version / notes                              |
|----------------|----------------------------------------------|
| Minecraft Java | 26.3                                         |
| Fabric Loader  | 0.20.1                                       |
| Fabric API     | 0.170.0+26.3                                 |
| Java           | 25 (the launcher-provided runtime is enough) |

The mod is **client-only**: it does not need to be installed on the server. It detects heads in
any world, but the default gift textures are the Hypixel presents.

### To build from source

| Tool   | Version / notes                                                 |
|--------|-----------------------------------------------------------------|
| JDK    | 25, with `JAVA_HOME` pointing to it                             |
| Gradle | Not needed: the wrapper (`gradlew` / `gradlew.bat`) is included |
| Git    | Optional, only to clone the repository                          |

Fabric Loom 1.20-SNAPSHOT (resolves to 1.20.2) is downloaded by Gradle.

The official template versions are used unchanged together with Mojang's official names (Minecraft 26.3 does not use
remapping). That is why the mixin is injected directly into
`Minecraft#startAttack()` without a refmap.

## Building, tests and installation

### Compile

From the project root (the folder containing `gradlew.bat`):

```powershell
# 1. Check the JDK: it must be Java 25
java -version

# 2. Run the JUnit 5 tests (84 tests, no Minecraft runtime needed)
.\gradlew.bat test

# 3. Compile and package the mod
.\gradlew.bat build
```

On Linux/macOS use `./gradlew` instead of `.\gradlew.bat`.

The first build downloads Minecraft 26.3, Fabric Loader and Fabric API through Loom, so it needs
internet access and can take a while. Later builds reuse the cache. Test reports are written to
`build/reports/tests/test/index.html`.

The artifact is written to `build/libs/hypixel_gift-2026.1.0.jar` (use that one; the `-sources.jar` is
optional). The version is read from `version.txt` at the project root, which is also bundled in the
JAR. Change that file and push it to `main` to publish a new version for the runtime update check.

### Install

**Fabric / vanilla launcher**

1. Install Fabric Loader 0.20.1 for Minecraft 26.3.
2. Download Fabric API 0.170.0+26.3.
3. Copy `hypixel_gift-2026.1.0.jar` and the Fabric API jar to `%APPDATA%\.minecraft\mods\`.
4. Launch the Fabric 26.3 profile.

**Lunar Client**

Lunar Client with the Fabric profile (Minecraft 26.3) loads mods from its own isolated folder, not
from `.minecraft\mods`:

- **Profile 26.3 mods**: `%USERPROFILE%\.lunarclient\profiles\26\mods\fabric-26.3\`
  (that is where `hypixel_gift-2026.1.0.jar` goes; Fabric API `0.170.0+26.3` ships with the profile).
- **Configuration and data**: Lunar uses `%APPDATA%\.minecraft` as its game directory, so the mod
  creates its files in `%APPDATA%\.minecraft\config\presents-tracker\`.
- Launch the **26** profile (Fabric), not `vanilla-26`.

### Check that it loaded

- `java -version` must report 25 when building.
- The game log should contain `Presents Tracker loaded ...`.
- Options → Controls should list the `Hypixel Presents Tracker` key category.

## Usage

### Quick start

1. Install the mod (see above) and join a world or the Hypixel server.
2. Heads with the Hypixel present textures are detected automatically: a blue 3D box and a stable
   number appear over each one, and the nearest one is gold.
3. Follow the block GPS arrow in the middle of the view or the HUD line
   `Go first to #K (D m away)`.
4. Left click a gift once you open it: it is marked as collected and disappears from the numbered
   list.
5. Right click a wrongly detected head: it is discarded. Right click it again to restore it.
6. Press `H` to show/hide the HUD.
7. To start over with another account run `/hypixelgift reset` and then
   `/hypixelgift reset confirm` (a backup is written first).

### Keys

| Action        | Default key | Where to change it                            |
|---------------|-------------|-----------------------------------------------|
| Show/hide HUD | `H`         | Options → Controls → Hypixel Presents Tracker |

**Right click** on an already tracked head discards it (or restores it when it was discarded); only
in that case is the vanilla use cancelled. Everywhere else the held item or block is used as in
vanilla.

### Detection

When you enter a world or server, the mod walks the heads of the chunks loaded around the player (chunk/block-entity
load events plus a periodic rescan every 40 ticks). For every head it extracts
the texture from its profile and compares it with the stored patterns:

- If it matches a gift texture → it is registered as `FOUND` (blue box) and joins the numbered
  collector list.
- If it does not match and does not exist yet → it is not stored. It will only be registered if it
  matches a pattern later.
- If it already exists → its metadata is refreshed and its state is preserved.

There is no automatic blank registration. Detection is not limited to the Hypixel server: it works
in any world, but it only marks heads whose skin matches the gift patterns.

### Collector mode

Looking at a confirmed gift:

1. **Left click** → marks it as collected. The box and number disappear and the others keep their
   identifier.
2. **Right click** on a tracked head → discards it (it stops being drawn and numbered) or restores
   it when it was discarded. Useful to remove false positives when a game mode shows more heads
   than the ones that are actually gifts.

Left click is detected in `Minecraft#startAttack()` and right click in
`Minecraft#startUseItem()`, so they work even when the block is
protected (lobbies, housing, adventure mode) and without modifying the block. The vanilla attack is
not cancelled; use is only cancelled when right click discards/restores a tracked head.

Every action is saved immediately to `presents.json`.

### HUD

It is shown in the top-left corner over a semi-transparent background:

```
PRESENTS TRACKER
Confirmados: 5
Recolectados: 2 / 5
Por recolectar: 3
Progreso: 40%
Meta global (Lobby → modos): ||||||      49 / 95 (52%)
Ve primero al n.º 2 (a 18 m)
Coord: 120, 65, -48
```

- **Confirmed**: `FOUND` gifts on the current map, including already collected ones.
- **Collected**: `FOUND` gifts already marked as collected.
- **Left to collect / Progress**: confirmed − collected and its percentage.
- **Global goal**: a 12-character `|` bar with the collected `FOUND` gifts of every map stored in
  `presents.json` (not only the current one) out of the 95 gifts on the server. The label reminds
  you of the recommended order: Lobby first, then the other game modes. It is read-only: it never
  modifies or deletes records, so progress from old maps keeps counting.
- **Go first to #K**: the nearest pending gift from the player's position, measured to the centre
  of its 3D box. Numbers are assigned once over the full confirmed list (collected gifts included),
  ordered by found date and then coordinates: collecting a gift does not renumber the others, so a
  gift's number never goes back to 1. When none is left, it says they are all collected.

The HUD is attached after the vanilla `scoreboard` element with
`HudElementRegistry.attachElementAfter`, so it inherits the F1 hide behaviour. Toggle it with `H`.

### Settings and patterns

There are no custom screens. Settings live in `settings.json`:

| Field                   | Effect                                        |
|-------------------------|-----------------------------------------------|
| `hudEnabled`            | Shows or hides the HUD (`H` also changes it). |
| `renderEnabled`         | Draws or hides the 3D boxes.                  |
| `giftSignaturesEnabled` | Enables automatic texture detection.          |
| `autosaveIntervalTicks` | Autosave interval (20–12000 ticks).           |
| `backupIntervalMinutes` | How often a backup is created (0–1440).       |
| `maxBackups`            | How many backups are kept (1–200).            |

Patterns are edited in `gift-textures.json`. The two Hypixel present textures are already included
by default.

### Update notifications

At startup, the mod reads its bundled `version.txt` and asynchronously fetches
`https://raw.githubusercontent.com/RubenArtz/Hypixel-Presents-Tracker/main/version.txt`. If the
remote version is newer (numeric dotted comparison, optional leading `v`), it shows a chat message
10 seconds after entering any server or world, in English or the selected Spanish locale with links
to GitHub and CurseForge. Leaving before the delay cancels the message and rejoining starts the
10-second wait again; it is shown at most once per game session. Offline sessions, HTTP errors and
invalid version files are ignored. To publish an update, change `version.txt` at the project root
and push it to `main`; the build, `fabric.mod.json`, the JAR and the GitHub check all use that same
version.

### Reset all tracking

Useful when starting with a new account. It is a client command, so it needs no server permission:

```
/hypixelgift reset          shows a warning and does nothing yet
/hypixelgift reset confirm  archives presents.json and clears every record
```

Before clearing anything, the current `presents.json` is copied to
`backups/presents-before-reset-<UTC>.json`. Gift patterns (`gift-textures.json`) and settings are
kept, and nothing is cleared if the archive cannot be written.

### Troubleshooting

- **The mod appears in English**: `en_us` is the fallback. Included Spanish variants are `es_es`,
  `es_mx`, `es_ar`, `es_cl`, `es_ec`, `es_uy` and `es_ve`; check Options → Language.
- **Nothing is detected**: only heads whose texture matches `gift-textures.json` are tracked. If that
  file exists but lacks the present hashes, nothing will match; delete it to regenerate the defaults (back it up first
  if you added custom patterns).
- **Too many heads detected**: some decorative heads share a gift texture. Right click them to
  discard them.
- **Numbers have gaps**: numbers are stable identifiers. After collecting #1 the next one is #2, not
  #1 again; gaps are expected.
- **`/hypixelgift` does not exist**: it is a client command, so it is only available in a world and
  when the mod is loaded. Make sure no other mod registers the same name.

## Persistence

Folder: `.minecraft/config/presents-tracker/` (resolved with
`FabricLoader.getInstance().getConfigDir().resolve("presents-tracker")`).

| File                                  | Contents                                                                                                              |
|---------------------------------------|-----------------------------------------------------------------------------------------------------------------------|
| `presents.json`                       | Main registry.                                                                                                        |
| `presents.json.tmp`                   | Temporary file of the atomic write; it only exists while saving or after an interruption.                             |
| `settings.json`                       | Settings (see above).                                                                                                 |
| `gift-textures.json`                  | Gift texture patterns (`{"version":1,"textures":["<hash>", ...]}`); created with the two known presents when missing. |
| `backups/presents-<UTC>.json`         | Rotating backups.                                                                                                     |
| `backups/corrupt-presents-<UTC>.json` | Copy of the corrupt `presents.json` moved aside during recovery.                                                      |
| `backups/corrupt-tmp-<UTC>.json`      | Copy of an invalid `presents.json.tmp` moved aside.                                                                   |

### `presents.json` schema

```json
{
  "version": 1,
  "savedAt": "2026-12-22T10:15:30.123Z",
  "records": [
    {
      "id": "8b1f0d2e-6a0e-3a54-9f0e-2f1d3c4b5a69",
      "mapId": "server:mx.hypixel.net|HYPIXEL|minecraft:overworld",
      "x": 120,
      "y": 65,
      "z": -48,
      "headType": "PLAYER",
      "textureId": "a1b2c3d4e5f6...",
      "profileName": "Presents",
      "profileId": "00000000-0000-0000-0000-000000000000",
      "box": [
        120.248,
        65.0,
        -47.752,
        120.752,
        65.502,
        -47.248
      ],
      "state": "FOUND",
      "discoveredAt": "2026-12-22T10:14:02.001Z",
      "foundAt": "2026-12-22T10:14:30.000Z",
      "autoFound": true,
      "collected": false,
      "collectedAt": null
    }
  ]
}
```

- `id`: deterministic UUID `UUID.nameUUIDFromBytes("presents-tracker:" + mapId + ":" + x + "," + y + "," + z)`.
- `box`: `[minX, minY, minZ, maxX, maxY, maxZ]` in world coordinates, rounded to 6 decimals; when
  the block shape cannot be computed the default standing-head box is used:
  `(x+0.25, y, z+0.25)–(x+0.75, y+0.5, z+0.75)`.
- `headType`: `PLAYER`, `SKELETON`, `WITHER_SKELETON`, `ZOMBIE`, `CREEPER`, `PIGLIN`, `DRAGON`,
  `CUSTOM` or `UNKNOWN`.
- `textureId`: short hash extracted from the profile texture URL (no query or fragment; `null` when
  there is no texture or it exceeds 256 characters).
- `state`: `FOUND` (code 2), `DISCARDED` (code 0) or `LOCALIZED` (code 1, a legacy record that is
  kept but no longer shown). `discoveredAt` / `foundAt` are ISO-8601 UTC instants.
- `autoFound`: `true` when `FOUND` was set by texture detection, `false` when confirmed manually.
  Removing a pattern only reverts the automatic ones.
- `collected` / `collectedAt`: only meaningful on `FOUND`. They mean the player already picked up
  that gift and when. The gift stays confirmed but stops being numbered. Old files without the
  fields load as not collected.

### Saving, backups and recovery

- **Atomic write**: `presents.json.tmp` is written, forced to disk with `FileChannel.force(true)`
  and moved with `ATOMIC_MOVE` (or `REPLACE_EXISTING` as a fallback), with retries and growing
  delays when another process (antivirus, indexer) locks the file.
- **Autosave**: every `autosaveIntervalTicks` when there are unsaved changes, plus an immediate
  save after every collection/restore and when disconnecting or closing the client.
- **Backups**: on save, a copy is written to `backups/` when none exists or when
  `backupIntervalMinutes` elapsed (`0` = every save). Only a valid `presents.json` is copied and
  the newest `maxBackups` are kept.
- **Loading**:
    1. When a valid `presents.json.tmp` exists it is promoted over `presents.json` (it was a complete
       save interrupted before the rename). An invalid `tmp` is moved aside.
    2. When `presents.json` is valid it is loaded; invalid individual records are skipped with a
       warning.
    3. When it is corrupt it is moved aside and the newest valid backup is restored.
    4. With no valid backups the registry starts empty. Incidents are shown as a chat warning.
- **Different map**: changing map or world never deletes records; only what is shown for the
  current map is filtered.

There are no in-game delete or import buttons: the only in-game data management is
`/hypixelgift reset` (which archives first); `presents.json` and its backups can also be managed
manually from the file explorer.

## Map identity

`MapIdentityResolver` recomputes the identifier on every client tick:

- **Singleplayer**: `singleplayer:<worldFolder>|<dimension>`, for example
  `singleplayer:My World|minecraft:overworld`.
- **Multiplayer**: `server:<ip>|<normalizedSidebarTitleOrDefault>|<dimension>`, for example
  `server:mx.hypixel.net|HYPIXEL|minecraft:overworld`. The sidebar title distinguishes
  lobby/game mode; `§` codes are removed, spaces collapsed, characters limited to 48 and `|` and `@`
  replaced by `_`.
- The dimension comes from `mc.level.dimension().identifier()`.

Changing map clears the detection caches and rebuilds the render and HUD snapshots, but records
from every map stay untouched.

## Architecture

```
src/main/java/artzstudio/dev/hypixel_gift/
  HypixelGift.java                  Mod constants (id, logger)
  tracker/                          Pure logic, no Minecraft dependencies (JUnit testable)
    HeadState.java                  0 = DISCARDED (hidden), 1 = LOCALIZED (legacy, hidden), 2 = FOUND (blue)
    HeadType.java                   Head types
    HeadGeometry.java               Default boxes, validation, rounding
    DetectedHead.java               Immutable description of a detected head
    HeadIdentifier.java             Type, position key, deterministic UUID, texture from profile
    HeadData.java                   Persistent record
    HeadStats.java                  Aggregated statistics
    MapIdentity.java                Map identifier construction/description
    GiftSignatures.java             Gift texture patterns (gift-textures.json, default textures)
    HeadRegistry.java               In-memory registry: pattern registration, collection, merge, version
    CollectorTargets.java           Numbering, counts and nearest distance (pure)
    PersistenceManager.java         JSON, atomic writes, backups, recovery
    TrackerSettings.java            Settings with limits
    ConfigManager.java              settings.json loading/saving
    PersistenceException.java       Import/parse error
src/client/java/artzstudio/dev/hypixel_gift/client/
  PresentsTrackerClient.java        Client entrypoint and coordinator (events, tick, saving)
  ResetTrackingCommand.java         /presents reset command (archives and clears all tracking)
  MapIdentityResolver.java          Identifier of the current map
  HeadDetectionManager.java         Chunk/block-entity scanning and head description
  HeadInteractionHandler.java       Left click (collect) and right click (discard/restore) -> registry
  HeadRenderManager.java            Numbered box snapshot, block GPS arrow and gizmo drawing
  HudManager.java                   HUD element and cached nearest target
  mixin/MinecraftAttackMixin.java   Injection into Minecraft#startAttack()
  mixin/MinecraftUseMixin.java      Injection into Minecraft#startUseItem()
src/client/resources/
  hypixel_gift.client.mixins.json
  assets/hypixel_gift/lang/en_us.json, es_es.json, es_mx.json, es_ar.json, es_cl.json, es_ec.json, es_uy.json, es_ve.json
src/test/java/artzstudio/dev/hypixel_gift/tracker/
  HeadIdentifierTest, HeadGeometryTest, MapIdentityTest, GiftSignaturesTest,
  HeadRegistryTest, CollectorTargetsTest, PersistenceManagerTest, ConfigManagerTest,
  TrackerFlowTest
```

Separation of responsibilities:

- **Detection**: `HeadDetectionManager` listens to `ClientChunkEvents.CHUNK_LOAD/UNLOAD` and
  `ClientBlockEntityEvents.BLOCK_ENTITY_LOAD/UNLOAD`, and also rescans loaded chunks every 40 ticks
  to catch heads placed by other players and profiles that arrive late (a head's profile is retried
  up to 100 times). It keeps a `LongOpenHashSet` of loaded chunks and never walks the world per
  frame. Every head goes through `registry.registerFromDetection(head, now, isKnownGift)`: when its
  texture matches a pattern it is registered as `FOUND · AUTO`; when it does not match and does not
  exist yet it is not stored.
- **Interaction**: `MinecraftAttackMixin` calls `HeadInteractionHandler.onAttackClick` at the
  `HEAD` of `Minecraft#startAttack()` (once per press) and `MinecraftUseMixin` calls
  `HeadInteractionHandler.onUseClick` at the `HEAD` of `Minecraft#startUseItem()`
  (discards/restores the tracked head and may cancel vanilla use). The handler resolves the head
  under the crosshair and applies `registry.collect(...)` or `registry.applyUnmark(...)`, shows the
  action-bar message and saves.
- **Render**: `HeadRenderManager` rebuilds an immutable snapshot on the client thread (boxes with
  color and width, labels with color and scale, centre of the nearest target) only when the
  registry version, map, render setting or nearest target changes. In
  `LevelRenderEvents.BEFORE_GIZMOS` the render thread only reads that snapshot and emits
  `Gizmos.cuboid(...).setAlwaysOnTop()` (boxes and arrow cubes) and
  `Gizmos.billboardText(...).setAlwaysOnTop()` inside
  `context.levelRenderer().collectPerFrameRenderThreadGizmos()`.
- **HUD**: `HudManager` caches the collector counts and nearest target per registry version, map
  and player position; rendering only reads the snapshot.
- **Registry**: `HeadRegistry` uses `recordsById`, `idByPositionKey`, `idsByMap` (insertion order)
  and a `version` counter that only changes on real mutations; returned views are unmodifiable
  copies.

## Technical decisions

- **Mixin in `startAttack` instead of `AttackBlockCallback`**: `AttackBlockCallback` only fires
  inside `MultiPlayerGameMode.startDestroyBlock`, after checking whether the block is protected;
  on Hypixel (lobbies, housing, adventure mode) it would never be called. `startAttack()` runs on
  every left-click press regardless of protection.
- **Vanilla gizmos with `setAlwaysOnTop()`**: they avoid custom shaders or pipelines, do not
  interfere with vanilla rendering and keep boxes and numbers visible at any distance.
- **Markers readable from far away**: the nearest target uses an 8 px gold box and a 4.5 scale
  number; the rest use cyan numbers at 2.2 scale, because white gets lost against the sky, clouds
  and bright textures.
- **Solid-cube GPS arrow**: built from small filled `AABB`s (`GizmoStyle.fill`) placed in the
  camera plane (`position`, `forwardVector`, `upVector`, `leftVector`), so it stays centered in the
  view and can rotate in any direction even though gizmos are axis-aligned boxes. The direction is
  computed from the camera yaw and the target position, so it also points correctly in third
  person.
- **Saved coordinates, not loaded blocks**: boxes are generated from `presents.json` and do not
  depend on the chunk being loaded.
- **One record per map + position**: re-detecting or interacting again never duplicates; the
  deterministic UUID keeps identity stable across sessions.
- **Map = server + sidebar title + dimension** (or world + dimension in singleplayer): records
  stay separated per lobby/game mode and changing map never deletes anything.
- **No blank registration, only real gifts**: heads are always detected, but only stored when
  their texture matches a known gift. Boxes and the HUD only show confirmed gifts. Legacy
  `LOCALIZED` records are kept for compatibility and stay hidden.
- **Compare the texture hash instead of the full base64**: Minecraft stores the skin as
  `{"textures":{"SKIN":{"url":"http://textures.minecraft.net/texture/<hash>"}}}` encoded in
  base64. `HeadIdentifier` decodes it and extracts `<hash>` (`textureId`), unique per skin and
  independent of JSON whitespace or formatting. The two Hypixel event textures are hardcoded as
  defaults.
- **Sticky collection and stable numbering**: `collected` / `collectedAt` only make sense on
  `FOUND`; any state change clears them. Numbers are assigned over the full confirmed list (collected included), ordered
  by found date and then coordinates: collecting one keeps the
  others' numbers instead of restarting at 1. The "nearest" is measured from the player to the
  centre of the saved 3D box.
- **Lock-free render thread**: render and HUD snapshots are immutable and published through
  `volatile` fields; the render thread never touches the registry's mutable structures.

## Tests

`.\gradlew.bat test` runs 84 JUnit 5 tests over the pure layer (no Minecraft runtime needed):

- `HeadIdentifierTest`: head types by block id, deterministic UUID, position keys, default and
  custom texture extraction, URL normalization and malformed data.
- `HeadGeometryTest`: default box, validation/normalization, local shape to world conversion.
- `MapIdentityTest`: singleplayer and multiplayer identity, sidebar normalization, sanitizing and
  readable descriptions.
- `GiftSignaturesTest`: creation with the default presents, an empty list that is respected, corrupt
  or future-version files, hash/URL/base64 normalization (with line breaks), adding, deduplicating,
  saving, reloading and removing patterns, and invalid entries skipped with a warning.
- `HeadRegistryTest`: state codes and colors, detection that does not register normal heads but
  does register gift textures, duplicate-free re-detection, collection/restoration, map separation,
  statistics, import merging, validation and ordering.
- `CollectorTargetsTest`: numbering only uncollected `FOUND` gifts of the current map, stable order
  by date and coordinates, stable identifiers when collecting/restoring, counts, global goal adding
  collected gifts from every map without deleting records, distance to the box centre, nearest tie
  breaking and the no-target case.
- `PersistenceManagerTest`: round trip of every field (including `DISCARDED`, `autoFound`,
  `collected` and `collectedAt`), recovery after restart, periodic backups and rotation, zero
  interval, corrupt main file with/without backups, valid `tmp` promoted, incomplete or corrupt
  `tmp`, invalid records skipped, unsupported version, export/import, atomic writes, integrity
  under concurrent readers and recovery after closing Minecraft.
- `ConfigManagerTest`: defaults, save/reload, corrupt file, limits and rejection of non-object JSON.
- `TrackerFlowTest`: full lifecycle (no blank registration, one legacy hidden pending head, marking
  a real gift, discarding a decoy, restart, duplicate-free rescan, map switch, save failure, reset
  and export/import).
- `VersionNotifierTest`: version comparison and normalization, bundled `version.txt`, and update
  detection against a local HTTP server (newer, same, invalid and missing responses).
- `UpdateNotificationGateTest`: 10-second delay after joining a server, cancel and restart when
  leaving/rejoining, and delivery once per session.

## Recommended in-game verification

1. `.\gradlew.bat build` and copy the jar together with Fabric API to `mods` (on Lunar, to the
   profile 26 folder shown above).
2. Enter your own world or Hypixel: heads with the two gift textures must be marked automatically (blue box and number)
   and the rest must not appear.
3. The HUD shows `Confirmed`, `Collected`, `Left to collect`, `Progress` and `Go first to #K`.
4. Walk toward another gift: the nearest target turns gold with a thicker box and a much bigger
   number; the rest are blue with cyan numbers. A block arrow appears in front of the view pointing
   at that gift: it turns with you and animates while you move.
5. Left click the aimed gift: it is marked as collected, disappears and the others keep their
   number.
6. Close Minecraft completely and reopen it: records, states, patterns, boxes, numbers and HUD are
   restored.
7. Change dimension or world: records from the previous world remain in `presents.json` and no
   boxes from the other map appear.
8. Press `H`: the HUD hides/shows; press F1: the HUD hides with the vanilla interface.
