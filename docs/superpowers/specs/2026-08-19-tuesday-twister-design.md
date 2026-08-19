# Tuesday Twister — Design Spec (v1: the original Wither Storm)

- Date: 2026-08-19
- Status: active
- Autonomy: autonomous
- Slug: `tuesday-twister` · Repo: `carmelosantana/minecraft-tuesday-twister`
- Target version: `0.1.0`
- Paper `26.1.2 build 74` · Java `25` · Maven group `org.xpfarm` · package `org.xpfarm.tuesdaytwister`

## 1. Concept

A killable raid-boss recreation of the **original** Wither Storm from *Minecraft: Story Mode*,
assembled entirely from **server-side primitives** so it works on vanilla clients with no resource
pack. It is summoned on demand, grows on a timer and by devouring terrain and mobs, roams toward the
nearest player, and is defeated only by destroying its exposed **command-block core**.

This is v1 of a planned family. Later variants (different materials, speeds, behaviors — e.g. a slow
concrete storm) reuse this engine; the phase/ability/material data is designed to be data-driven so a
variant is a config profile, not a fork. v1 ships the compact original faithfully.

## 2. Locked decisions (from the requirements interview)

| Decision | Choice |
|---|---|
| Core role | Killable raid boss (boss bar, HP, weak point, phases) |
| Summoning | Admin command **and** on-brand craftable summon item (the "Command Block Book") |
| Growth driver | **Time + consumption** — grows on a timer and by eating blocks/mobs |
| World damage | **Real damage + auto-restore** — genuinely eats/corrupts terrain, snapshots originals, restores on death or despawn |
| Phase scope | **Compact 3-phase** (Super-Wither → The Storm → Destroyer) |

## 3. The three phases (v1)

| Phase | Name | Appearance | Abilities unlocked | Vulnerable? |
|---|---|---|---|---|
| 1 | Super-Wither | Compact dark mass, 3 heads, purple eyes, core visible | Fires amplified wither skulls; slow passive block absorption; hunts nearest player | No (immune) |
| 2 | The Storm | Larger, tentacles emerge, **1** tractor beam | Tractor beam (pull blocks/mobs/players + Wither Sickness); tentacle smash; corruption aura begins | No (immune) |
| 3 | Destroyer | Massive, **3** tractor beams, full tentacles, storm ambience | Roar broadcast to server; speed boost + long-distance chase; peak absorption; **core exposed & attackable** | Yes (core only) |

Growth is a single **progress** value. Time adds progress per second; each eaten block/mob adds
progress. Crossing configured thresholds advances the phase and re-scales the rig. Phase 3 caps
growth and exposes the core. The storm is **damage-immune until phase 3**; only hits on the exposed
command-block core reduce boss-bar HP. HP to 0 → death → world restore → configured loot.

## 4. Feature report — keep / defer / impossible

**KEEP (v1, server-side feasible):**
1. Multi-block-display body that visibly grows through the 3 phases
2. Three heads with glowing purple eyes
3. Tractor beam (particle cone + inward velocity), scaling 1→3 beams by phase
4. Block consumption → growth loop (with snapshot for restore)
5. Writhing tentacles as display-entity chains (procedural grab/smash approximation)
6. Command-block core as the weak point / kill condition
7. Withering corruption aura converting nearby terrain to dark/ash blocks (restored on death)
8. Wither Sickness debuff on caught players/mobs (`WITHER` potion effect)
9. Relentless nearest-player tracking + self chunk-loading
10. Roar broadcast + storm ambience (sounds, cosmetic lightning, cloud particles)
11. Distance-aware boss bar
12. Amplified flaming wither-skull projectiles

**DEFER (later versions / variant system):**
- Formidi-Bomb split into the 9-head second form
- Interior "Bowels" command-block arena (built arena + teleport, not a true internal dimension)
- Withered Symbiont mini-boss add
- Phases 5–7 escalation
- Canonical multiblock summon (soul sand + wither-skulls + command block build detection)

**CANNOT do in a plugin (needs a client mod / resource pack):**
- A single true giant entity with one hitbox and real skeletal animation
- Smooth organic mesh / true mandible & eye deformation (approximated with cubic block displays)
- Distant renderer visible from 10,000+ blocks (bounded by client render distance)
- Custom boss-bar HUD graphics

## 5. Architecture (isolated, single-purpose units)

- **`TuesdayTwister`** (JavaPlugin) — bootstrap: load config, register command + listeners, restore
  orphaned snapshots and remove orphaned rig entities on enable, restore/clean on disable.
- **`StormManager`** — owns the set of active `WitherStorm` instances (default max 1), spawn/despawn,
  lookup by id, enforces the cap.
- **`WitherStorm`** — one boss instance: id, world/location, phase, growth progress, HP, target
  player, owns its `StormRig`, `BossBar`, `TractorBeam`s, `CorruptionField`, and `WorldSnapshot`.
- **`PhaseModel`** — immutable per-phase data (relative scale, beam count, move speed, ability flags,
  corruption/consumption rates). Data-driven from config so variants reuse it.
- **`StormRig`** — builds and updates the visual body from `BlockDisplay`/`ItemDisplay` entities
  (dark shell, purple-eye heads, tentacle chains). Handles growth via transformation-matrix scaling
  with display interpolation. Tags every entity with a PDC key so it is recoverable/cleanable.
- **`StormTicker`** (repeating task) — per-tick: move rig toward target, add time-progress, run
  consumption + corruption + beams for the current phase, advance phase on threshold, force-load the
  storm's chunk, update boss bar, drive ambience.
- **`TractorBeam`** — particle cone from an eye; applies inward velocity + `WITHER` to caught entities.
- **`Consumption`** — finds nearby eligible blocks/mobs, records each in `WorldSnapshot`, animates a
  temporary display lerping into the body, sets source to air / removes mob, adds growth progress.
- **`CorruptionField`** — converts terrain in an expanding radius to the corruption palette,
  recording each original in `WorldSnapshot`.
- **`WorldSnapshot`** — records `(location → original BlockData)`; **persisted to disk** per storm so
  a restart can restore. `restore()` reverts and clears; used on death, despawn, and startup cleanup.
- **`CoreWeakPoint`** — the command-block core `Interaction` entity, spawned/exposed at phase 3; its
  hits route damage to the owning `WitherStorm`.
- **`SummonItem`** — the "Command Block Book" item (custom model-data-free, name + lore + PDC tag),
  optional shaped recipe, and the right-click handler that summons a storm (Bedrock-safe).
- **`TwisterCommand`** — `/twister` subcommands (below).
- **`Config`** — typed accessors + validation + reload.

**No hidden vanilla Wither.** HP is a tracked value with our own `BossBar`; wither-skull projectiles
are spawned directly as `WitherSkull` entities. This keeps full control (no stray Wither AI, no
Wither breaking blocks or spawning its own bar).

## 6. Commands (base `/twister`, alias `/tuesdaytwister`)

| Subcommand | Args | Permission | Effect |
|---|---|---|---|
| `spawn` | `[player\|x y z] [world]` | `tuesdaytwister.summon` | Summon a storm at target (default: sender location) |
| `despawn` | `[all]` | `tuesdaytwister.admin` | Remove nearest / all storms and restore worlds |
| `give` | `[player]` | `tuesdaytwister.summon` | Give the Command Block Book item |
| `list` | — | `tuesdaytwister.admin` | List active storms (id, world, phase, HP) |
| `info` | — | `tuesdaytwister.summon` | Status of the nearest storm |
| `reload` | — | `tuesdaytwister.admin` | Reload config |

## 7. Permissions

| Node | Default | Gates |
|---|---|---|
| `tuesdaytwister.summon` | op | `spawn`, `give`, `info`, using the summon item |
| `tuesdaytwister.admin` | op | `despawn`, `list`, `reload` |

## 8. Events listened

- `PlayerInteractEvent` — Command Block Book right-click → summon (permission-checked).
- `PlayerQuitEvent` — retarget a storm whose target logged off.
- `EntityDamageByEntityEvent` — player hitting the `CoreWeakPoint`/core → route damage; cancel damage to immune-phase rig entities.
- Plugin disable / server stop — restore all worlds, remove all rig entities, persist/clear snapshots.
- Plugin enable — restore orphaned snapshots, remove orphaned PDC-tagged rig entities.

## 9. Configuration (`config.yml`, all validated with sane defaults)

- `max-active-storms` (int, default 1)
- `health` (double, default 400) — core HP
- `growth`: `time-progress-per-second`, `progress-per-block`, `progress-per-mob`, `phase2-threshold`, `phase3-threshold`
- `movement`: `phase-speed` per phase, `leash-range`, `despawn-after-seconds`, `force-load-chunks` (bool)
- `tractor-beam`: `radius`, `pull-strength`, `wither-duration-ticks`, `wither-amplifier`
- `consumption`: `radius`, `max-blocks-per-tick`, protected-blocks list (bedrock, container guard)
- `corruption`: `radius`, `palette` (ordered block list)
- `skulls`: `interval-ticks`, `power`, `incendiary` (bool)
- `world-restore`: `on-death` (bool), `on-despawn` (bool), `persist-snapshots` (bool)
- `ambience`: `roar` (bool), `lightning` (bool), `cloud-particles` (bool)
- `loot`: configurable item list dropped on death (default: 1 nether star)
- `summon-item`: `enabled` (bool), `recipe-enabled` (bool)

External services: **none** (no Ollama/Umami).

## 10. Persistence

- **World snapshots** — flat file per active storm under the plugin data folder
  (`snapshots/<stormId>.dat` or similar), written as blocks are eaten/corrupted so a crash/restart can
  still restore. On clean death/despawn: restore then delete. On enable: any leftover snapshot files
  are treated as orphaned storms → restore world, delete file.
- **Rig entity recovery** — every display/interaction entity carries a PDC key
  (`tuesdaytwister:rig` with the storm id). On enable, all such entities in loaded worlds are removed
  (they cannot be re-animated cleanly across restart in v1; the world is restored instead).
- No player data stored.

## 11. Geyser / Floodgate / Bedrock safety

- Summoning uses a **right-click item**, not a chat form — Bedrock-safe.
- Display entities, boss bars, particles, sounds, and velocity-based pull all render for Bedrock via
  Geyser translation; no Java-only UI.
- No inventory GUI in v1. No custom model data required (uses vanilla block/item displays).
- Command output is plain text (Adventure components), safe for Bedrock.

## 12. Acceptance checks (basis for gate 6 tests + gate 7a runtime verification)

1. `/twister spawn` creates a storm: boss bar appears, display rig is visible, phase = 1.
2. Over time and by eating blocks, progress advances phase 1→2→3 at the configured thresholds; the rig visibly grows; active tractor beams scale 1→3.
3. A tractor beam pulls nearby entities toward the storm and applies the Wither effect.
4. Every eaten/corrupted block is recorded; on death and on `/twister despawn` the world is restored to its original blocks.
5. The storm is damage-immune during phases 1–2; in phase 3, hitting the exposed core reduces boss-bar HP; reaching 0 kills it, restores the world, and drops the configured loot.
6. On a mid-fight server restart, enable restores any orphaned snapshot and removes orphaned rig entities (no lingering blocks or displays).
7. Geyser: a Bedrock client sees the boss bar, hears the sounds, sees the rig, is pulled by the beam, and can use the Command Block Book via right-click.
8. `/twister reload` applies new config values without a restart.
9. `mvn --batch-mode --no-transfer-progress clean verify` passes, including `PluginDescriptorTest`.

## 13. Known limitations (v1)

- Visual fidelity is an approximation: cubic block displays, not a smooth organic mesh; tentacle
  motion is procedural.
- No client-side distant rendering (bounded by client entity render distance).
- Deferred to later versions: Formidi-Bomb second form, Bowels interior arena, Withered Symbiont,
  phases 5–7, and the canonical multiblock (soul sand + wither-skulls + command block) summon.
- Rig entities are not re-animated across a restart; the world is restored and the storm removed
  instead. A storm does not survive a server restart in v1.
- No gates are intentionally withheld — status is **active** and the plugin runs the full lifecycle.

## 14. Naming chain

| Link | Value |
|---|---|
| Slug | `tuesday-twister` |
| Repository | `carmelosantana/minecraft-tuesday-twister` |
| Maven `artifactId` | `tuesday-twister` (group `org.xpfarm`) |
| Releasable JAR | `tuesday-twister-<version>.jar` (shaded) |
| Updater destination | `tuesday-twister.jar` |
| `plugin.yml` name | `TuesdayTwister` |
