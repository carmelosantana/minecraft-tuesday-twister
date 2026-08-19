# New or Edited Plugin Checklist

Copy this file for one plugin and replace every `<...>` field. Leave an unchecked box with a short explanation when a gate is not complete; do not silently remove inapplicable checks.

- Plugin name: `TuesdayTwister`
- Slug: `tuesday-twister`
- Repository: `carmelosantana/minecraft-tuesday-twister`
- Owner: `Carmelo Santana`
- Target version: `0.1.0`
- Paper version: `26.1.2 build 74`
- Java version: `25`
- Updater destination: `tuesday-twister.jar`
- External services: `none`
- Status: `active`
- Autonomy: `autonomous`

## 1. Scope

- [x] Status is explicitly recorded as active, experimental, or excluded. — **active** (runs full lifecycle; no gates withheld).
- [x] Purpose, commands, events, permissions, configuration, persistence, and acceptance checks are defined.
- [x] Known limitations and any intentionally withheld gates are recorded.

> Full design: [`docs/superpowers/specs/2026-08-19-tuesday-twister-design.md`](superpowers/specs/2026-08-19-tuesday-twister-design.md).
> Fields below came from the requirements interview (core role, summoning, growth driver, world-damage
> handling, phase scope) plus a dispatched web-research pass on the Wither Storm's forms and on
> server-side Paper feasibility.

**Player-facing purpose.** Summons an on-brand replica of the original *Minecraft: Story Mode* Wither
Storm as a killable raid boss: it grows on a timer and by devouring terrain/mobs, sprouts tentacles
and tractor beams, roams toward players, corrupts the world, and is defeated by destroying its exposed
command-block core. World damage is real but auto-restored on death/despawn. v1 covers a compact
3-phase arc (Super-Wither → The Storm → Destroyer); later variants reuse the engine.

**Commands** (base `/twister`, alias `/tuesdaytwister`):
- `spawn [player|x y z] [world]` — summon (perm `tuesdaytwister.summon`)
- `despawn [all]` — remove nearest/all + restore world (perm `tuesdaytwister.admin`)
- `give [player]` — give the Command Block Book summon item (perm `tuesdaytwister.summon`)
- `list` — active storms (perm `tuesdaytwister.admin`)
- `info` — nearest storm status (perm `tuesdaytwister.summon`)
- `reload` — reload config (perm `tuesdaytwister.admin`)

**Events.** `PlayerInteractEvent` (Command Block Book → summon); `PlayerQuitEvent` (retarget on target
logout); `EntityDamageByEntityEvent` (route damage to the core, cancel damage to immune-phase rig);
plugin enable (restore orphaned snapshots, remove orphaned rig entities); plugin disable/server stop
(restore all worlds, remove all rig entities).

**Permissions.** `tuesdaytwister.summon` (op) — spawn/give/info/summon-item; `tuesdaytwister.admin`
(op) — despawn/list/reload.

**Configuration.** `max-active-storms`(default 1), `health`(400), `growth.*` (time + per-block +
per-mob progress and phase-2/3 thresholds), `movement.*` (per-phase speed, leash-range, despawn-after,
force-load-chunks), `tractor-beam.*` (radius, pull-strength, wither duration/amplifier),
`consumption.*` (radius, max-blocks-per-tick, protected blocks), `corruption.*` (radius, palette),
`skulls.*` (interval, power, incendiary), `world-restore.*` (on-death, on-despawn, persist-snapshots),
`ambience.*` (roar, lightning, cloud-particles), `loot` (default 1 nether star), `summon-item.*`
(enabled, recipe-enabled). All validated with defaults; `/twister reload` applies without restart.

**Persistence.** Per-storm world snapshot `(location → original BlockData)` persisted to a flat file
under the data folder so a crash/restart can still restore; restored+deleted on death/despawn; leftover
files on enable are treated as orphaned storms and restored. Every rig display/interaction entity
carries a PDC tag (`tuesdaytwister:rig`) for cleanup on enable. No player data stored.

**Dependencies.** Hard: Paper API only. Soft: none. Load order: none. No hidden vanilla Wither is used
(HP is tracked with a custom `BossBar`; skulls spawned directly as `WitherSkull` entities).

**External integrations.** `none` — no Ollama, Umami, or other outside-service calls.

**Acceptance checks.** (1) `/twister spawn` shows boss bar + rig at phase 1. (2) Time+consumption
advances phases 1→2→3; rig visibly grows; beams scale 1→3. (3) Tractor beam pulls entities and applies
Wither. (4) Eaten/corrupted blocks are restored on death and `/twister despawn`. (5) Immune in phases
1–2; in phase 3 hitting the exposed core lowers HP; 0 HP → death + restore + loot. (6) Mid-fight
restart: enable restores orphaned snapshot and removes orphaned rig. (7) Geyser client sees bar/sounds/
rig, is pulled by the beam, and can right-click the summon item. (8) `/twister reload` applies live.
(9) `mvn clean verify` passes incl. `PluginDescriptorTest`.

**Known limitations.** Visual fidelity is approximate (cubic block displays, procedural tentacles),
not a smooth mesh; no client-side distant rendering; storms do not survive a server restart (world is
restored, storm removed). **Deferred to later versions:** Formidi-Bomb second form, Bowels interior
arena, Withered Symbiont, phases 5–7, and the canonical multiblock (soul sand + wither-skulls + command
block) summon. **No gates intentionally withheld.**

**Naming chain.** Slug `tuesday-twister` → repo `carmelosantana/minecraft-tuesday-twister` → Maven
`artifactId` `tuesday-twister` (group `org.xpfarm`) → releasable JAR `tuesday-twister-<version>.jar`
(shaded) → updater destination `tuesday-twister.jar` → `plugin.yml` name `TuesdayTwister`.

## 2. Repository

- [ ] Repository is `carmelosantana/minecraft-tuesday-twister` with an SSH `origin` and `main` branch. — **BLOCKED by harness**, not by evidence. Local repo initialized on branch `main` with initial commit `cfa355d`. `gh repo create` was denied by the Claude Code auto-mode classifier; per `ENVIRONMENT.md` §GitHub Access and `minecraft-plugin-ecosystem` §5 this is a blocked prerequisite, not a gate failure, and must not be routed around. **Run verbatim to unblock** (then push): `gh repo create carmelosantana/minecraft-tuesday-twister --public --description "On-brand Wither Storm raid-boss generator for Paper (play.xpfarm.org)" --homepage "https://xpfarm.org"`, then `git remote add origin git@github.com:carmelosantana/minecraft-tuesday-twister.git`, then `git push -u origin main`.
- [x] Existing user-owned worktree changes were identified and preserved. — brand-new directory; only session-local `.claude/` (gitignored). Nothing to preserve.
- [x] No `herobrinesystems` references remain in source, metadata, workflows, remotes, or documentation. — scan clean; the sole hit is this checklist's own guard wording.

## 3. Metadata

- [x] AGPL-3.0-or-later `LICENSE` and Maven license metadata are present and consistent. — full AGPL `LICENSE`; POM `<licenses>` names AGPL-3.0-or-later.
- [x] `https://xpfarm.org` metadata and Carmelo Santana author metadata are present. — POM `<url>`/`<developers>`, `plugin.yml` `author`/`website`.
- [x] `play.xpfarm.org` is recorded as the public Minecraft server hostname where server identity is documented. — `README.md` join line.
- [x] New work uses the `org.xpfarm` Maven group, or an existing-coordinate compatibility decision is documented. — `org.xpfarm`, no carve-out.
- [x] Repository slug, artifact, releasable JAR, updater destination, and `plugin.yml` names are consistent. — `tuesday-twister` / `tuesday-twister` / `tuesday-twister-0.1.0.jar` / `tuesday-twister.jar` / `TuesdayTwister`.
- [x] No secrets committed in source, defaults, tests, logs, history, or documentation. — verified; `.claude/` local config gitignored.

## 4. Compatibility

- [ ] Java 25/Paper 26.1.2 build 74 compile succeeds and `plugin.yml` uses `api-version: '26.1'`, matching the API compiled against (see `PLUGIN_LIFECYCLE.md` §4 — a lower value opts the JAR into Paper's `Commodore` bytecode rewrites).
- [ ] Hard dependencies, soft dependencies, optional APIs, and load ordering were reviewed and declared.
- [ ] Geyser/Floodgate/ViaVersion review covers Bedrock-safe input, UI, inventory, identity, and protocol behavior.

## 5. External services

- [ ] External integrations are disabled by default or require explicit configuration and have bounded timeouts.
- [ ] Ollama/Umami-style external endpoints are optional and failure-tolerant when applicable.
- [ ] Endpoint failure cannot fail server/plugin startup, and diagnostics redact secrets.

## 6. Tests and build

- [ ] Unit tests cover separable logic, configuration, serialization, permissions, and failure paths where applicable.
- [ ] `PluginDescriptorTest` parses `plugin.yml` and `config.yml` with SnakeYAML and asserts `name`, `main`, a `String`-typed `api-version`, a fully-substituted `version`, every command the code looks up, every permission the code checks, and the declared soft dependencies.
- [ ] `mvn --batch-mode --no-transfer-progress clean verify` succeeds.
- [ ] The shaded releasable JAR and embedded `plugin.yml` were inspected; `original-*` JARs are excluded.

## 7. Matrix

- [ ] Fresh-volume [Legendary Java Minecraft Geyser Floodgate stack](https://github.com/TheRemote/Legendary-Java-Minecraft-Geyser-Floodgate) test covers every updater-managed plugin.
- [ ] Each updater-managed plugin's manifest `enabled` value, default state, and expected fresh-volume behavior are recorded separately.
- [ ] Paper, Geyser, Floodgate, and ViaVersion start successfully together.
- [ ] Affected commands, permissions, persistence, and configuration reload were exercised over RCON with no server-wide hot reload.
- [ ] Ollama and Umami unavailable-endpoint tests keep the server and plugins available when applicable.

## 8. CI/CD

- [x] Identical standard plugin Actions workflow is installed with the required triggers, Temurin 25 build, artifact, checksum, and release behavior. — `.github/workflows/build.yml`, copied verbatim from the standard contract.
- [ ] Successful main Actions run is recorded before tagging. — `minecraft-plugin-release`'s to tick; also pending the push above.
- [x] Workflow permissions contain no broader access than the documented contract. — `contents: write` only.

## 9. Release

- [ ] Semantic version matches the POM, plugin metadata, and `v<version>` tag.
- [ ] Successful tag Actions run and GitHub release are recorded.
- [ ] Release contains exactly one updater-matching JAR plus `SHA256SUMS.txt` and no `original-*` JAR.
- [ ] Downloaded release assets pass `sha256sum --check SHA256SUMS.txt`.

## 10. Updater

- [ ] Updater manifest/tests cover repository, destination, anchored asset regex, legacy globs, enabled state, and optional pin.
- [ ] Fresh install, upgrade, no-op, legacy archival, endpoint failure, and checksum failure behaviors pass.
- [ ] Updater dry-run uses a disposable directory and never a production plugin directory.
- [ ] Failure retains the installed JAR and default fail-open behavior permits Minecraft startup.

## 11. Deployment

Not a gate. Deployment is updater pickup: a verified release plus a correct manifest entry is all
this lifecycle owes. Leaving this section entirely unticked is the normal resting state and blocks
nothing — not release, not enrolment, not handoff.

- [ ] Enrolment confirmed live and correct: release sound, manifest entry on `origin/main`, gate 10 genuinely completed.
- [ ] Deployment evidence recorded, if and only if an operator relayed some. Otherwise note "enrolled, not known to be deployed" and leave unticked.

## 12. Handoff

- [ ] Current-state documentation refreshed with release, CI, updater, deployment, and local pending state.
- [ ] Known limitations, skipped checks, configuration or migration notes, rollback guidance, and follow-up owner are recorded.
- [ ] Evidence distinguishes source commit, published tag/release, updater state, and deployed state without exposing secrets.
- [ ] Client play-test obligation recorded with a named owner and a target date: `<owner>` / `<date>`.
- [ ] Client play-test outcome recorded once performed, covering Java join, Bedrock join, and any form, inventory, or rendered item behavior this plugin introduces. Leave unchecked with the owner and date above until the team has run it; an unchecked box here does not block a release, but an unrecorded obligation is a gate 12 failure.
- [ ] Public deployment reachability confirmed during that pass: `play.xpfarm.org` reaches the intended Java and Bedrock entry points.
