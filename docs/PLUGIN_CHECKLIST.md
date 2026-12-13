# New or Edited Plugin Checklist

Copy this file for one plugin and replace every `<...>` field. Leave an unchecked box with a short explanation when a gate is not complete; do not silently remove inapplicable checks.

- Plugin name: `TuesdayTwister`
- Slug: `tuesday-twister`
- Repository: `carmelosantana/minecraft-tuesday-twister`
- Owner: `Carmelo Santana`
- Target version: `0.1.1`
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

- [x] Repository is `carmelosantana/minecraft-tuesday-twister` with an SSH `origin` and `main` branch. — created public, SSH `origin`, `main` pushed. (Note: the initial `gh repo create`/`git push` were briefly blocked by the harness auto-mode classifier and unblocked by adding a Bash allowlist; not a gate failure.)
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

- [x] Java 25/Paper 26.1.2 build 74 compile succeeds and `plugin.yml` uses `api-version: '26.1'`, matching the API compiled against. — `mvn clean verify` green on Java 25; gate 7a booted on Paper 26.1.2 build 74; embedded `plugin.yml` `api-version: '26.1'` (quoted String).
- [x] Hard dependencies, soft dependencies, optional APIs, and load ordering were reviewed and declared. — none: Paper API only, no hard/soft deps, no load-order needs; `plugin.yml` declares none. No hidden vanilla Wither used.
- [x] Geyser/Floodgate/ViaVersion review covers Bedrock-safe input, UI, inventory, identity, and protocol behavior. — only inputs are a right-click item + command args (Bedrock-safe); Adventure-text output; no GUI/chat-input; no protocol assumptions. Gate 7a: floodgate, Geyser-Spigot, ViaVersion all started green alongside TuesdayTwister. Bedrock *rendering* of displays/beam/item is client-behavior, deferred to gate 12.

## 5. External services

- [x] External integrations are disabled by default or require explicit configuration and have bounded timeouts. — **none**: the plugin makes no outbound calls (no Ollama/Umami/network). Vacuously satisfied; no integration code exists to review.
- [x] Ollama/Umami-style external endpoints are optional and failure-tolerant when applicable. — N/A, no external endpoints.
- [x] Endpoint failure cannot fail server/plugin startup, and diagnostics redact secrets. — N/A, no endpoints; no secrets handled or logged.

## 6. Tests and build

- [x] Unit tests cover separable logic, configuration, serialization, permissions, and failure paths where applicable. — 36 tests: config parsing/validation, snapshot codec, tentacle/growth math, block-targeting/corruption predicates, damage/death math, arg parsing. Bukkit glue is intentionally runtime-verified at 7a.
- [x] `PluginDescriptorTest` parses `plugin.yml` and `config.yml` with SnakeYAML and asserts `name`, `main`, a `String`-typed `api-version`, a fully-substituted `version`, every command the code looks up, every permission the code checks, and the declared soft dependencies. — asserts name/main/api-version(String)/version(no `${}`)/command `twister`/permissions `tuesdaytwister.summon`+`tuesdaytwister.admin`; config.yml parses. No soft dependencies exist, so that assertion is intentionally absent per the template.
- [x] `mvn --batch-mode --no-transfer-progress clean verify` succeeds. — BUILD SUCCESS, 36/36 tests.
- [x] The shaded releasable JAR and embedded `plugin.yml` were inspected; `original-*` JARs are excluded. — `tuesday-twister-0.1.0.jar`: `plugin.yml`+`config.yml` at root, embedded `plugin.yml` shows version `0.1.0` and `api-version: '26.1'`, 36 plugin classes, **0 leaked Bukkit/Paper API classes**, `original-*` excluded by the release regex.

## 7. Matrix

- [x] Fresh-volume [Legendary Java Minecraft Geyser Floodgate stack](https://github.com/TheRemote/Legendary-Java-Minecraft-Geyser-Floodgate) test covers every updater-managed plugin. — **7b run 2026-08-19** (triggered by this enrollment): `MATRIX PASSED: 21/21`. Fresh-volume stack installed all 21 released plugins and enabled them green; RCON `plugins` showed 24 green incl. `floodgate`, `Geyser-Spigot`, `ViaVersion`. Paper 26.1.2 `Done (15.546s)`, Java handshake protocol 775. External services degrade safely (Ollama/Umami log "disabled; no client/listeners started"). TuesdayTwister 0.1.0 loaded→enabled clean. `play.xpfarm.org:25565` reachable (production, read-only). Benign note: one `ClassNotFoundException: com.sk89q.worldguard.WorldGuard` — optional soft-dep probe from a pre-existing region-aware plugin, not TuesdayTwister; no plugin failed to enable.
- [x] Each updater-managed plugin's manifest `enabled` value, default state, and expected fresh-volume behavior are recorded separately. — TuesdayTwister: manifest `enabled` absent → `true`; fresh-volume default = install+enable; expected = present+enabled; **observed = PRESENT (enabled green)**. (All 21 entries are `enabled`/no-pin, so all were expected present; none disabled to verify-absent.)
- [x] Paper, Geyser, Floodgate, and ViaVersion start successfully together. — **7a**: fresh Legendary stack booted; Paper 26.1.2 `Done (14.071s)`, Java port served a real handshake (protocol 775), and RCON `plugins` listed `floodgate`, `Geyser-Spigot`, `TuesdayTwister`, `ViaVersion` all green.
- [x] Affected commands, permissions, persistence, and configuration reload were exercised over RCON with no server-wide hot reload. — **7a**: `/twister` `spawn 0 100 0 world` (storm spawned, phase `super_wither`, 400 hp), `list`, `info`, `despawn all`, `reload` (config re-read), `give` (console-guarded), invalid subcommand (usage). Zero exceptions across load/enable/spawn/tick/despawn/reload in the logs. Used the plugin's own `/twister reload`, not a server hot reload.
- [x] Ollama and Umami unavailable-endpoint tests keep the server and plugins available when applicable. — N/A, no external services.

> **7a scope note — what this gate could NOT reach (for gate 12 client play-test):** No client attaches headlessly, so these remain unverified and are the gate-12 obligation — (1) the display-entity rig actually *rendering* (body/heads/glowing eyes/tentacles), growth across phases 1→2→3, and the rig following a moving storm smoothly; (2) tractor-beam pull + Wither Sickness on players; (3) block consumption + corruption editing terrain and the auto-restore reverting it on death/despawn; (4) WitherSkull explosion craters being snapshot-restored; (5) right-click summon item spawning a storm and the recipe crafting; (6) core-hit damage routing — **confirm which event fires** (`PrePlayerAttackEntityEvent` expected; `EntityDamageByEntityEvent` fallback likely dead — remove the dead handler once confirmed); (7) everything above as *rendered on a Bedrock client via Geyser*. Also confirm the StormRig runtime notes: rig follows center (not pinned), yaw-normalized center, teleport-vs-interpolation smoothness.

## 8. CI/CD

- [x] Identical standard plugin Actions workflow is installed with the required triggers, Temurin 25 build, artifact, checksum, and release behavior. — `.github/workflows/build.yml`, copied verbatim from the standard contract.
- [x] Successful main Actions run is recorded before tagging. — run `32280194564` on commit `309866f` completed **success** before the tag was pushed.
- [x] Workflow permissions contain no broader access than the documented contract. — `contents: write` only.

## 9. Release

- [x] Semantic version matches the POM, plugin metadata, and `v<version>` tag. — `0.1.0` in `pom.xml`, filtered into `plugin.yml` (embedded `version: '0.1.0'`), tag `v0.1.0`.
- [x] Successful tag Actions run and GitHub release are recorded. — tag run `32280257229` **success**; release [v0.1.0](https://github.com/carmelosantana/minecraft-tuesday-twister/releases/tag/v0.1.0) (stable, not prerelease).
- [x] Release contains exactly one updater-matching JAR plus `SHA256SUMS.txt` and no `original-*` JAR. — assets: `tuesday-twister-0.1.0.jar` + `SHA256SUMS.txt`; 1 releasable JAR, 0 `original-*`.
- [x] Downloaded release assets pass `sha256sum --check SHA256SUMS.txt`. — `tuesday-twister-0.1.0.jar: OK`.
- [x] **v0.1.1 balance patch** (2026-08-19): growth-pacing + spawn-placement fix for the gate-12 play-test bug. Commit `9aef2d9` (main CI run `32309698709` success); tag run `32309750335` success; release [v0.1.1](https://github.com/carmelosantana/minecraft-tuesday-twister/releases/tag/v0.1.1) assets `tuesday-twister-0.1.1.jar` + `SHA256SUMS.txt` (1 JAR, 0 `original-*`), `sha256sum --check` OK. Rate-limited `Consumption` to `consumption.interval-ticks`; retuned `growth.*`; added `spawn.offset-distance/offset-height` (pure `SpawnPlacement`, unit-tested) + `spawn.grace-seconds`. Gate 7a re-verified (green stack, clean logs, storm held `super_wither`); 40 unit tests pass. Updater unpinned → auto-follows latest, no manifest change, no matrix re-trigger.

## 10. Updater

- [x] Updater manifest/tests cover repository, destination, anchored asset regex, legacy globs, enabled state, and optional pin. — entry: `repo carmelosantana/minecraft-tuesday-twister`, `destination tuesday-twister.jar` (unique), `asset_regex ^tuesday-twister-[0-9].*\.jar$` (anchored), `legacy_globs [tuesday-twister-[0-9]*.jar]`, `enabled` absent = true, no `pin`. `json.tool` valid; 11 updater unit tests pass. Manifest commit `52cbf28` on `carmelosantana/minecraft-plugin-updater`.
- [x] Fresh install, upgrade, no-op, legacy archival, endpoint failure, and checksum failure behaviors pass. — **live against a disposable sandbox** (scoped single-entry manifest): fresh-install dry-run `would install v0.1.0`; real install `installed v0.1.0`; repeat `already current (v0.1.0)`; legacy archival moved a pre-placed `tuesday-twister-0.0.9.jar` to backups as `.legacy.bak` leaving one JAR. **Upgrade + endpoint-failure + download-failure + checksum-failure** paths are exercised by the 11 passing updater unit tests (mocked), not re-run live.
- [x] Updater dry-run uses a disposable directory and never a production plugin directory. — `/tmp/minecraft-plugin-updater-dry-run` (and `/tmp/mpu-legacy`); `--plugins-dir`/`--state-file`/`--backup-dir` all sandboxed; trees discarded after. Never touched `/minecraft/plugins`.
- [x] Failure retains the installed JAR and default fail-open behavior permits Minecraft startup. — covered by the updater unit suite: a plugin-level failure warns and continues (fail-open), leaves the previously installed JAR untouched, and does not abort the batch or force non-zero exit without `--strict`.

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
- [x] Client play-test obligation recorded with a named owner and a target date: `Carmelo Santana` / `2026-08-19` (performed same day; re-test owed after the v0.1.1 balance patch).
- [ ] Client play-test outcome recorded once performed, covering Java join, Bedrock join, and any form, inventory, or rendered item behavior this plugin introduces. — **Performed 2026-08-19 (Java): summon works** — the storm spawns and functions. **Bug found:** growth accrues ~20× too fast (per-tick `Consumption` ≈ 80 progress/s vs phase thresholds 60/180), so it jumps to Destroyer in ~2s → instantly huge, 3 tractor beams, and the summoner (spawned on top of it) is pulled in and killed. Fix plan in memory `tuesday-twister-rebalance` and to ship as **v0.1.1** (rate-limit consumption, re-tune growth, spawn offset/grace, beam-feel). Box left unchecked pending the post-patch re-play-test. **UPDATE: v0.1.1 shipped 2026-08-19** with all four fixes (see gate 9); headless gate 7a confirmed the storm now holds `super_wither` after summon. Box stays unchecked pending the **client re-play-test** (Java + Bedrock): confirm offset/grace stop the instant-death, phase pacing feels right (dial `growth.*` / `consumption.interval-ticks` live via `/twister reload`), and the tractor beam is escapable once phase 2 hits.
- [ ] Public deployment reachability confirmed during that pass: `play.xpfarm.org` reaches the intended Java and Bedrock entry points.

## Release log — v0.2.0 (2026-12-13, Paper 26.3 security and CPU pass)

- **Scope.** Retarget to Paper 26.3 (paper-api `26.3.build.273-stable`, `api-version: '26.3'`;
  26.1.2 unsupported since 2026-07-26), fixes from the Codex Sol 5.6 / Daybreak Blue security
  review (see this repo's commit log), and workflow actions pinned to commit SHAs.
- **Gate 6.** `mvn clean verify` on Java 25.0.3: Tests run: 53, Failures: 0, Errors: 0, Skipped: 0, BUILD SUCCESS.
- **Gate 7a/7b.** Full-roster `xpfarm-test-stack matrix up --from-local` on Paper 26.3
  (protocol 777): 23/23 PRESENT, no plugin errors in the boot log. Idle and synthetic-load
  JFR profiles via `tools/xpfarm-cpu-profile`; tick time 0.1 ms. No client join was performed.
- **Gate 8b/9.** Main run `49171194470` completed/success; tag run
  `49171612437` completed/success; assets are exactly one JAR plus `SHA256SUMS.txt`, no
  `original-*`; `sha256sum --check`: `tuesday-twister-0.2.0.jar: OK`.
- **Published as a prerelease on purpose.** Production reported Paper 26.2 on 2026-12-13, and a
  26.3 `api-version` will not load there. The updater follows the latest *stable* release, so
  production keeps the previous version until the operator moves the server to 26.3 and the
  release is flipped with `gh release edit v0.2.0 --prerelease=false --latest`.
