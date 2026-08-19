# TuesdayTwister Engine Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Implement the server-side Wither Storm raid boss — a growing, tentacled, tractor-beaming boss defeated by its command-block core — per `docs/superpowers/specs/2026-08-19-tuesday-twister-design.md`.

**Architecture:** One `StormManager` owns active `WitherStorm` instances and drives them from a single repeating task. Each `WitherStorm` holds its phase/progress/health, a `StormRig` (the display-entity body), a `WorldSnapshot` (for restore), a boss bar, and an ordered list of `StormBehavior` plug-ins (tractor beam, consumption, corruption, core) invoked each tick and gated by phase. No hidden vanilla Wither — HP is tracked in `WitherStorm` with a Bukkit `BossBar`; projectiles are spawned directly as `WitherSkull` entities.

**Tech Stack:** Java 25, Paper API 26.1.2, JOML (`org.joml`, bundled with Paper) for Display transforms, JUnit 5, SnakeYAML (test classpath, via paper-api), Maven Shade.

## Global Constraints

- Java 25; Paper `26.1.2` build 74; `api-version: '26.1'` in `plugin.yml`; Maven group `org.xpfarm`; main package `org.xpfarm.tuesdaytwister`.
- Every `.java` file starts with the AGPL-3.0-or-later header block used across the repo (see `TuesdayTwisterPlugin.java`). Owner: Carmelo Santana; ownership `carmelosantana`.
- No external services (no Ollama/Umami, no network calls). The external-services contract does not apply because there are none — do not add any.
- Geyser/Floodgate/ViaVersion safety: the only player input is a **right-click** item and **command** args — both Bedrock-safe. No chat-input prompts, no Java-only GUI. Boss bars, display entities, particles, sounds, and velocity all translate through Geyser. Never assume a client protocol version.
- TDD: write unit tests with each task for logic separable from the server runtime (config parsing, serialization, phase/growth math, predicates, arg parsing). Do **not** write tests that require a live `Bukkit.getServer()` — that behavior is proven at gate 7a runtime verification, not in `mvn verify`. `org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(Reader)` works headlessly and IS available for config tests.
- Commit after each task with a `feat:`/`test:` message. Keep files focused and single-responsibility.
- When a task adds a `getCommand(...)` or `hasPermission(...)`, the matching assertion goes into `PluginDescriptorTest` in the same task.

## File Structure

```
src/main/java/org/xpfarm/tuesdaytwister/
  TuesdayTwisterPlugin.java        # bootstrap (exists as stub; Task 8 fills it)
  Keys.java                        # NamespacedKey holder                     (Task 1)
  config/TwisterConfig.java        # typed config accessors + validation + reload (Task 1)
  config/Phase.java                # SUPER_WITHER/STORM/DESTROYER enum         (Task 1)
  world/WorldSnapshot.java         # record/restore/persist blocks            (Task 2)
  world/SnapshotCodec.java         # pure line encode/decode                  (Task 2)
  storm/StormRig.java              # display-entity body/heads/tentacles      (Task 3)
  storm/Tentacles.java             # pure tentacle offset math                (Task 3)
  storm/WitherStorm.java           # aggregate state + tick loop              (Task 4)
  storm/GrowthModel.java           # pure progress->phase / bossbar math      (Task 4)
  storm/StormBehavior.java         # behavior interface                       (Task 4)
  ability/TractorBeam.java         # StormBehavior                            (Task 5)
  ability/Consumption.java         # StormBehavior                            (Task 5)
  ability/Corruption.java          # StormBehavior                            (Task 5)
  ability/BlockTargeting.java      # pure eligibility predicates              (Task 5)
  core/CoreWeakPoint.java          # StormBehavior: core hitbox + death       (Task 6)
  storm/StormManager.java          # active set, cap, global tick, cleanup    (Task 7)
  item/SummonItem.java             # Command Block Book item + recipe         (Task 8)
  command/TwisterCommand.java      # /twister subcommands + tab-complete      (Task 8)
  command/LocationArgs.java        # pure arg parsing                         (Task 8)
  listener/StormListener.java      # interact/quit/attack routing             (Task 8)
src/test/java/org/xpfarm/tuesdaytwister/
  PluginDescriptorTest.java        # exists; Task 8 keeps assertions current
  config/TwisterConfigTest.java                                              (Task 1)
  world/SnapshotCodecTest.java                                              (Task 2)
  storm/TentaclesTest.java                                                  (Task 3)
  storm/GrowthModelTest.java                                                (Task 4)
  ability/BlockTargetingTest.java                                          (Task 5)
  core/CoreWeakPointTest.java (pure death/damage math only)                (Task 6)
  storm/StormManagerTest.java (pure nearest/cap math only, if separable)   (Task 7)
  command/LocationArgsTest.java                                            (Task 8)
```

Also extend `src/main/resources/config.yml` with a `core:` section in Task 1 (see below).

---

### Task 1: Keys, Phase, and TwisterConfig

**Files:**
- Create: `src/main/java/org/xpfarm/tuesdaytwister/Keys.java`
- Create: `src/main/java/org/xpfarm/tuesdaytwister/config/Phase.java`
- Create: `src/main/java/org/xpfarm/tuesdaytwister/config/TwisterConfig.java`
- Modify: `src/main/resources/config.yml` (add `core:` section)
- Test: `src/test/java/org/xpfarm/tuesdaytwister/config/TwisterConfigTest.java`

**Interfaces:**
- Produces:
  - `Keys`: constructed `new Keys(Plugin plugin)`; public final fields `NamespacedKey rig` (`"rig"`), `NamespacedKey core` (`"core"`), `NamespacedKey stormId` (`"storm_id"`), `NamespacedKey summonItem` (`"summon_item"`).
  - `Phase` enum: `SUPER_WITHER(1,0,false,false,false)`, `STORM(2,1,true,true,false)`, `DESTROYER(3,3,true,true,true)`. Constructor `(int level, int beamCount, boolean tentacles, boolean corrupts, boolean coreExposed)`. Accessors `int level()`, `int beamCount()`, `boolean tentacles()`, `boolean corrupts()`, `boolean coreExposed()`. Static `Phase fromLevel(int)`; `Phase next()` returns next up to DESTROYER (DESTROYER.next()==DESTROYER).
  - `TwisterConfig`: `new TwisterConfig(JavaPlugin plugin)` (reads `plugin.getConfig()`), and `TwisterConfig(FileConfiguration cfg)` (package-visible, for tests). `void reload(JavaPlugin plugin)`. Accessors listed below.

**Config accessors (exact names, all validated — see validation rules):**
`int maxActiveStorms()`, `double health()`,
`double timeProgressPerSecond()`, `double progressPerBlock()`, `double progressPerMob()`, `double phase2Threshold()`, `double phase3Threshold()`,
`double phaseSpeed(int level)` (level 1-3; reads list `movement.phase-speed`), `int leashRange()`, `int despawnAfterSeconds()`, `boolean forceLoadChunks()`,
`int beamRadius()`, `double beamPullStrength()`, `int witherDurationTicks()`, `int witherAmplifier()`,
`int consumptionRadius()`, `int maxBlocksPerTick()`, `Set<Material> protectedBlocks()`,
`int corruptionRadius()`, `List<Material> corruptionPalette()`,
`int skullIntervalTicks()`, `int skullPower()`, `boolean skullIncendiary()`,
`boolean restoreOnDeath()`, `boolean restoreOnDespawn()`, `boolean persistSnapshots()`,
`boolean ambienceRoar()`, `boolean ambienceLightning()`, `boolean ambienceCloudParticles()`,
`List<LootEntry> loot()` where `record LootEntry(Material material, int amount)` is a nested public record,
`boolean summonItemEnabled()`, `boolean recipeEnabled()`,
`double coreHitboxWidth()`, `double coreHitboxHeight()`, `double coreDamagePerHit()`.

**Validation rules (clamp + warn via `plugin.getLogger().warning`, never throw):**
- Numeric minimums: `maxActiveStorms>=1`, `health>0`, all radii `>=1`, `maxBlocksPerTick>=0`, thresholds `>=0` and `phase3Threshold>=phase2Threshold` (if not, set `phase3=phase2`), `skullIntervalTicks>=1`, `despawnAfterSeconds>=1`, `leashRange>=1`, `coreDamagePerHit>0`, `coreHitbox*>0`.
- `protectedBlocks`/`corruptionPalette`/`loot` materials: parse via `Material.matchMaterial(String)`; skip and warn on unknown; palette must have >=1 valid entry else fall back to `List.of(Material.OBSIDIAN)`.
- `loot` entries parse `"MATERIAL:amount"`; unknown material or amount<1 → skip+warn.
- `phaseSpeed`: list `movement.phase-speed` must have 3 entries; if missing/short, default `[0.10,0.15,0.28]`; `phaseSpeed(level)` returns element `level-1`, clamped `level` to 1..3.

**config.yml addition (append after the `world-restore` block, before `ambience`):**
```yaml
core:
  hitbox-width: 3.0
  hitbox-height: 3.0
  damage-per-hit: 10.0
```

- [ ] **Step 1: Write failing tests** in `TwisterConfigTest` using `YamlConfiguration.loadConfiguration(new StringReader(yaml))`:
  - `defaultsLoad`: load the shipped `config.yml` text (paste a minimal valid copy or load from `src/main/resources/config.yml` via `Path`), assert `maxActiveStorms()==1`, `health()==400.0`, `phase2Threshold()==60.0`, `beamRadius()==24`, `protectedBlocks()` contains `Material.BEDROCK`, `corruptionPalette().get(0)==Material.COBBLED_DEEPSLATE`, `loot()` equals `[LootEntry(NETHER_STAR,1)]`, `coreDamagePerHit()==10.0`.
  - `phase3BelowPhase2IsClamped`: config with `growth.phase3-threshold: 10` and `phase2-threshold: 60` → `phase3Threshold()==60.0`.
  - `unknownProtectedBlockIsSkipped`: `consumption.protected-blocks: [BEDROCK, NOT_A_BLOCK]` → `protectedBlocks()` contains BEDROCK, size 1.
  - `emptyPaletteFallsBackToObsidian`: `corruption.palette: []` → `corruptionPalette()` equals `[OBSIDIAN]`.
  - `maxActiveStormsFloorIsOne`: `max-active-storms: 0` → `maxActiveStorms()==1`.
  - `phaseFromLevelAndNext`: `Phase.fromLevel(2)==STORM`; `STORM.beamCount()==1`; `DESTROYER.next()==DESTROYER`; `SUPER_WITHER.next()==STORM`.
- [ ] **Step 2: Run tests, verify they fail** (`source ~/.sdkman/bin/sdkman-init.sh && mvn -q -Dtest=TwisterConfigTest test`) — expect compile failure / assertion failure.
- [ ] **Step 3: Implement** `Keys`, `Phase`, `TwisterConfig`, and the config.yml addition per interfaces + validation above.
- [ ] **Step 4: Run tests, verify pass.**
- [ ] **Step 5: Commit** (`git add -A && git commit -m "feat: config, phase, and namespaced keys"`).

---

### Task 2: WorldSnapshot + SnapshotCodec

**Files:**
- Create: `src/main/java/org/xpfarm/tuesdaytwister/world/SnapshotCodec.java`
- Create: `src/main/java/org/xpfarm/tuesdaytwister/world/WorldSnapshot.java`
- Test: `src/test/java/org/xpfarm/tuesdaytwister/world/SnapshotCodecTest.java`

**Interfaces:**
- Produces:
  - `SnapshotCodec` (pure, no Bukkit): `record Entry(String world, int x, int y, int z, String blockData)`. `static String encode(Entry)` → `"world;x;y;z;blockData"` (blockData is the last field, may contain no `;` — Bukkit block-data strings use `[...]` not `;`, so split with limit 5). `static Entry decode(String line)` (throws `IllegalArgumentException` on malformed). `static String header(String worldName)` and file is header line `"# tuesday-twister snapshot v1"` then entries.
  - `WorldSnapshot`: `new WorldSnapshot(Plugin plugin, UUID stormId, boolean persist)`. `void record(Block block)` — if the block's location not already recorded, capture `block.getBlockData().getAsString()` keyed by a packed long location; buffer it; if persist, append to `snapshots/<stormId>.dat`. `void restore()` — for each recorded entry, `world.getBlockAt(x,y,z).setBlockData(Bukkit.createBlockData(str), false)`, then clear buffer and delete the file. `int size()`. `static List<UUID> findOrphans(Plugin plugin)` — list `snapshots/*.dat` stems parseable as UUID. `static WorldSnapshot loadOrphan(Plugin plugin, UUID id)` — read file into buffer (persist=true) so `restore()` reverts it.

**Notes for implementer:** de-dupe recorded locations with a `Set<Long>` using `BlockKey` packing (you may inline `world+","+x+","+y+","+z` in a `LinkedHashSet<String>` for order+dedupe; keep it simple). Restoring must not re-trigger physics: pass `applyPhysics=false`. File dir: `new File(plugin.getDataFolder(), "snapshots")`, `mkdirs()` on first write.

- [ ] **Step 1: Write failing tests** in `SnapshotCodecTest` (pure):
  - `roundTrip`: `Entry e = new Entry("world", 1, -60, 3, "minecraft:oak_stairs[facing=east,half=top]")`; `decode(encode(e)).equals(e)`.
  - `decodeSplitsOnlyFirstFour`: a blockData containing `,` and `[]` survives intact.
  - `malformedThrows`: `decode("only;three;parts")` throws `IllegalArgumentException`.
- [ ] **Step 2: Run tests, verify fail.**
- [ ] **Step 3: Implement** `SnapshotCodec` then `WorldSnapshot`.
- [ ] **Step 4: Run tests, verify pass.**
- [ ] **Step 5: Commit.**

---

### Task 3: StormRig + Tentacles

**Files:**
- Create: `src/main/java/org/xpfarm/tuesdaytwister/storm/Tentacles.java`
- Create: `src/main/java/org/xpfarm/tuesdaytwister/storm/StormRig.java`
- Test: `src/test/java/org/xpfarm/tuesdaytwister/storm/TentaclesTest.java`

**Interfaces:**
- Consumes: `Keys`, `Phase`.
- Produces:
  - `Tentacles` (pure): `static org.joml.Vector3f segmentOffset(int segmentIndex, int segmentCount, long tick, double reach)` — returns a downward-and-out offset with a sine sway: base `y = -(segmentIndex+1) * (reach/segmentCount)`; `x = (float)(Math.sin((tick*0.1)+segmentIndex*0.6) * 0.4 * (segmentIndex+1))`; `z = (float)(Math.cos((tick*0.1)+segmentIndex*0.6) * 0.4 * (segmentIndex+1))`. Deterministic for given inputs.
  - `StormRig`: `new StormRig(Plugin plugin, Keys keys, UUID stormId)`. `void spawn(Location center, Phase phase)` — spawn a body core `BlockDisplay` (e.g. `Material.CRYING_OBSIDIAN`), three head `BlockDisplay`s (`Material.OBSIDIAN` with `Material.PURPLE_STAINED_GLASS` eye displays) arranged around center, and per-phase tentacle chains (0 in phase1, N in phase2/3). Tag every entity's PDC: `pdc.set(keys.rig, PersistentDataType.STRING, stormId.toString())`. `void update(Location center, Phase phase, double growthFraction, long tick)` — reposition all entities relative to `center`, set each display's `Transformation` scale to `baseScale * (1 + growthFraction)` per phase base scale (phase1≈1.0, phase2≈2.0, phase3≈3.5), animate tentacle segments via `Tentacles.segmentOffset`, and use `setInterpolationDelay(0)`/`setInterpolationDuration(2)` so motion is smooth. Add/remove tentacle chains when phase increases. `void remove()` — remove all spawned entities. `List<UUID> entityIds()`.

**Implementer guidance (Bukkit glue):** spawn with `world.spawn(loc, BlockDisplay.class, d -> {...})`. Set the shown block via `display.setBlock(Material.X.createBlockData())`. Set transform via `display.setTransformation(new Transformation(new Vector3f(tx,ty,tz), new Quaternionf(), new Vector3f(sx,sy,sz), new Quaternionf()))`. Set `display.setBrightness(new Display.Brightness(15,15))` on eyes so they glow. Keep total entity count modest (target ≤ ~40 displays at phase 3) for Bedrock/perf. Store spawned entities in typed lists so `update`/`remove` can address them.

- [ ] **Step 1: Write failing tests** in `TentaclesTest` (pure):
  - `firstSegmentIsBelowCenter`: `segmentOffset(0,4,0,8).y < 0`.
  - `deeperSegmentIsLower`: `segmentOffset(3,4,0,8).y < segmentOffset(0,4,0,8).y`.
  - `swayIsDeterministic`: two calls with identical args are `equals`.
  - `swayChangesWithTick`: `segmentOffset(0,4,0,8)` != `segmentOffset(0,4,10,8)` in x or z.
- [ ] **Step 2: Run, verify fail.**
- [ ] **Step 3: Implement** `Tentacles` then `StormRig`.
- [ ] **Step 4: Run, verify pass** (only `Tentacles` is unit-tested; `StormRig` glue is runtime-verified at gate 7a).
- [ ] **Step 5: Commit.**

---

### Task 4: WitherStorm + GrowthModel + StormBehavior

**Files:**
- Create: `src/main/java/org/xpfarm/tuesdaytwister/storm/StormBehavior.java`
- Create: `src/main/java/org/xpfarm/tuesdaytwister/storm/GrowthModel.java`
- Create: `src/main/java/org/xpfarm/tuesdaytwister/storm/WitherStorm.java`
- Test: `src/test/java/org/xpfarm/tuesdaytwister/storm/GrowthModelTest.java`

**Interfaces:**
- Consumes: `Keys`, `TwisterConfig`, `Phase`, `StormRig`, `WorldSnapshot`.
- Produces:
  - `interface StormBehavior { void tick(WitherStorm storm, long tick); default void onRemove(WitherStorm storm) {} }`.
  - `GrowthModel` (pure): `static Phase phaseFor(double progress, double p2, double p3)` → SUPER_WITHER below p2, STORM in [p2,p3), DESTROYER at ≥p3. `static double growthFraction(double progress, Phase phase, double p2, double p3)` → 0..1 within-phase fill (phase1: progress/p2; phase2: (progress-p2)/(p3-p2); phase3: 1.0), clamped 0..1, guarding divide-by-zero. `static double bossBarProgress(Phase phase, double progress, double p2, double p3, double health, double maxHealth)` → in phase1/2 return growth fill toward exposure `min(progress/p3,1)`; in phase3 return `health/maxHealth`.
  - `WitherStorm`: `new WitherStorm(Plugin plugin, Keys keys, TwisterConfig config, UUID id, Location center, StormRig rig, WorldSnapshot snapshot, BossBar bossBar, List<StormBehavior> behaviors)`. Accessors for behaviors: `UUID id()`, `World world()`, `Location center()` (returns a clone), `Phase phase()`, `Player target()`, `TwisterConfig config()`, `WorldSnapshot snapshot()`, `StormRig rig()`, `Plugin plugin()`, `Keys keys()`, `double health()`, `double progress()`, `boolean coreExposed()` (phase==DESTROYER). Mutators: `void addProgress(double amount)`, `void damage(double amount)`, `void setTarget(Player)`, `void moveCenter(Location newCenter)`. Lifecycle: `void tick(long tick)` and `boolean dead()`.

**WitherStorm.tick(long tick) sequence (implementer):**
1. `ticksAlive++`. Add `config.timeProgressPerSecond()/20.0` to progress.
2. Retarget: if `target==null` or offline or in another world or beyond `leashRange`, pick nearest online player in world within `leashRange`; if none for `despawnAfterSeconds`, mark for despawn (manager handles).
3. Move `center` toward target by `config.phaseSpeed(phase.level())` (horizontal + gentle vertical toward target eye height). If `forceLoadChunks`, `center.getChunk().setForceLoaded(true)` (and unforce the previous chunk when it changes).
4. Recompute `phase = GrowthModel.phaseFor(progress, p2, p3)`; if it increased, play roar/ambience on reaching DESTROYER (via config flags), and let `rig.update` grow.
5. Invoke each behavior whose phase-gate is satisfied (all behaviors are always ticked; each behavior checks the phase it needs — keep gating inside behaviors for decoupling), passing `(this, tick)`.
6. Fire wither skulls every `skullIntervalTicks` toward target (`WitherSkull`, `setYield(power)`, `setIsIncendiary(incendiary)`).
7. `rig.update(center, phase, GrowthModel.growthFraction(...), tick)`.
8. Update `bossBar.setProgress(GrowthModel.bossBarProgress(...))`, `setTitle` per phase name, and manage viewers by distance (add players within e.g. 128, remove beyond).
9. `dead()` returns true when health ≤ 0.

Damage rule: `damage(amount)` only reduces health when `coreExposed()`; otherwise ignored (immune phases 1–2).

- [ ] **Step 1: Write failing tests** in `GrowthModelTest` (pure), with p2=60, p3=180, maxHealth=400:
  - `phaseBoundaries`: `phaseFor(0,..)==SUPER_WITHER`, `phaseFor(60,..)==STORM`, `phaseFor(179,..)==STORM`, `phaseFor(180,..)==DESTROYER`, `phaseFor(500,..)==DESTROYER`.
  - `growthFractionWithinPhase`: `growthFraction(30,SUPER_WITHER,60,180)==0.5`; `growthFraction(120,STORM,60,180)==0.5`; `growthFraction(999,DESTROYER,..)==1.0`.
  - `growthFractionGuardsZeroSpan`: p2==p3 does not divide by zero (returns 1.0 in STORM).
  - `bossBarPhase3TracksHealth`: `bossBarProgress(DESTROYER,180,60,180,200,400)==0.5`.
  - `bossBarPreExposureTracksProgress`: `bossBarProgress(STORM,90,60,180,400,400)==0.5`.
- [ ] **Step 2: Run, verify fail.**
- [ ] **Step 3: Implement** `StormBehavior`, `GrowthModel`, `WitherStorm`.
- [ ] **Step 4: Run, verify pass.**
- [ ] **Step 5: Commit.**

---

### Task 5: Abilities — TractorBeam, Consumption, Corruption

**Files:**
- Create: `src/main/java/org/xpfarm/tuesdaytwister/ability/BlockTargeting.java`
- Create: `src/main/java/org/xpfarm/tuesdaytwister/ability/TractorBeam.java`
- Create: `src/main/java/org/xpfarm/tuesdaytwister/ability/Consumption.java`
- Create: `src/main/java/org/xpfarm/tuesdaytwister/ability/Corruption.java`
- Test: `src/test/java/org/xpfarm/tuesdaytwister/ability/BlockTargetingTest.java`

**Interfaces:**
- Consumes: `WitherStorm`, `TwisterConfig`, `Phase`, `WorldSnapshot`.
- Produces (all implement `StormBehavior`, no-arg constructors):
  - `TractorBeam` — phase-gated `if (!storm.phase().tentacles()) return;` (active phase2+). Each tick: for `n = storm.phase().beamCount()` beams, draw a particle line/cone from a head toward the ground/target using `DUST` purple `Particle.DustOptions`; pull entities (players, mobs) within `beamRadius` toward `center` by adding velocity `dir.multiply(pullStrength)`; apply `PotionEffect(WITHER, witherDurationTicks, witherAmplifier)` to caught players/mobs. Skip the storm's own display/interaction entities.
  - `Consumption` — always active (rate scales with phase). Each tick, eat up to `maxBlocksPerTick` eligible blocks nearest `center` within `consumptionRadius`: record each in `storm.snapshot()`, set to `AIR` (physics false), and `storm.addProgress(config.progressPerBlock())`. Also consume hostile/passive mobs within radius: remove and `addProgress(progressPerMob())`. Use `BlockTargeting` for eligibility.
  - `Corruption` — phase-gated `if (!storm.phase().corrupts()) return;` (phase2+). Each tick, convert a ring of surface blocks within `corruptionRadius` to the next palette material (record originals in snapshot first). Advance outward slowly; do not exceed radius.
  - `BlockTargeting` (pure): `static boolean isEdible(Material type, Set<Material> protectedBlocks)` → false for `AIR`/`CAVE_AIR`/`VOID_AIR`, false if `type` is in protectedBlocks or `type.isAir()`, false for `BEDROCK`, true otherwise. `static Material nextCorruption(Material current, List<Material> palette)` → if current not in palette return `palette.get(0)`, else return the next index capped at last.

- [ ] **Step 1: Write failing tests** in `BlockTargetingTest` (pure):
  - `airNotEdible`: `isEdible(Material.AIR, Set.of())` false.
  - `protectedNotEdible`: `isEdible(Material.CHEST, Set.of(Material.CHEST))` false.
  - `stoneEdible`: `isEdible(Material.STONE, Set.of(Material.CHEST))` true.
  - `bedrockNeverEdible`: `isEdible(Material.BEDROCK, Set.of())` false.
  - `nextCorruptionStartsAtFirst`: `nextCorruption(Material.GRASS_BLOCK, List.of(A,B,C))==A`.
  - `nextCorruptionAdvances`: `nextCorruption(A, [A,B,C])==B`; `nextCorruption(C,[A,B,C])==C`.
- [ ] **Step 2: Run, verify fail.**
- [ ] **Step 3: Implement** `BlockTargeting`, then the three behaviors.
- [ ] **Step 4: Run, verify pass** (behaviors' Bukkit glue is runtime-verified at gate 7a).
- [ ] **Step 5: Commit.**

---

### Task 6: CoreWeakPoint — hitbox, damage, death, loot, restore

**Files:**
- Create: `src/main/java/org/xpfarm/tuesdaytwister/core/CoreWeakPoint.java`
- Test: `src/test/java/org/xpfarm/tuesdaytwister/core/CoreWeakPointTest.java`

**Interfaces:**
- Consumes: `WitherStorm`, `Keys`, `TwisterConfig`.
- Produces:
  - `CoreWeakPoint implements StormBehavior`. Fields track the spawned `Interaction` entity id (nullable). `tick`: when `storm.coreExposed()` and no hitbox exists, spawn an `Interaction` at `center` sized `coreHitboxWidth`×`coreHitboxHeight`, tag PDC `keys.core = stormId` and `keys.rig = stormId`; while exposed, keep it positioned at `center`. When not exposed, ensure it is removed. `onRemove`: remove the hitbox.
  - Static pure helper `static boolean isDead(double healthAfterHit)` → `healthAfterHit <= 0`. (Kept trivial but unit-testable to lock the death threshold.)
  - Static pure helper `static double applyHit(double health, double perHit)` → `Math.max(0, health - perHit)`.

**Death handling location:** death (health≤0) is detected in `StormManager.tick` (Task 7) via `storm.dead()`. But the loot list and restore are config-driven and belong with the storm: add to `WitherStorm` in this task a `void die()` method (Task 4 created the class; extend it here) that: plays a death sound/particle, drops `config.loot()` as `ItemStack`s at `center`, and if `config.restoreOnDeath()` calls `snapshot().restore()`, then `rig.remove()` and removes the boss bar and core. Document in the report that `WitherStorm` was extended.

**Damage routing** is wired in Task 8's `StormListener` (attack on a `keys.core`-tagged Interaction → find storm by `keys.stormId` → `storm.damage(config.coreDamagePerHit())`). This task only provides `applyHit`/`isDead` and the hitbox lifecycle.

- [ ] **Step 1: Write failing tests** in `CoreWeakPointTest` (pure):
  - `applyHitReduces`: `applyHit(400,10)==390`.
  - `applyHitFloorsAtZero`: `applyHit(5,10)==0`.
  - `isDeadAtZero`: `isDead(0)` true; `isDead(0.5)` false.
- [ ] **Step 2: Run, verify fail.**
- [ ] **Step 3: Implement** `CoreWeakPoint` and extend `WitherStorm.die()`.
- [ ] **Step 4: Run, verify pass.**
- [ ] **Step 5: Commit.**

---

### Task 7: StormManager — active set, cap, global tick, cleanup

**Files:**
- Create: `src/main/java/org/xpfarm/tuesdaytwister/storm/StormManager.java`
- Test: `src/test/java/org/xpfarm/tuesdaytwister/storm/StormManagerTest.java` (only if a pure helper is extractable)

**Interfaces:**
- Consumes: everything above.
- Produces:
  - `StormManager`: `new StormManager(JavaPlugin plugin, Keys keys, TwisterConfig config)`. `Optional<WitherStorm> spawn(Location center)` — returns empty if at `maxActiveStorms` cap (caller messages the sender). Builds the storm: new `UUID`, `StormRig`, `WorldSnapshot(persist=config.persistSnapshots())`, `Bukkit.createBossBar(name, BarColor.PURPLE, BarStyle.SEGMENTED_10)`, behavior list `[new Consumption(), new TractorBeam(), new Corruption(), new CoreWeakPoint()]`, spawns the rig, registers in the active map. `void despawn(WitherStorm)` — restore-on-despawn if configured, remove rig/bossbar/core, drop from map. `void despawnAll()`. `Optional<WitherStorm> nearest(Location)`. `Collection<WitherStorm> active()`. `void start()` — schedule a single `runTaskTimer(plugin,this::tickAll,1L,1L)`. `void tickAll()` — increment a tick counter, `storm.tick(tick)` each; collect storms where `dead()` → `storm.die()` + remove; collect storms flagged for despawn → `despawn`. `void shutdown()` — cancel task, `despawnAll()` (which restores). `void cleanupOrphans()` — on enable: `WorldSnapshot.findOrphans` → `loadOrphan(...).restore()`; and remove any entity in loaded worlds whose PDC has `keys.rig` (orphaned rigs from a prior run).
  - Static pure helper (optional) `static WitherStorm nearestOf(Collection<WitherStorm> storms, Location loc)` if separable enough to test distance selection; otherwise skip the test file and note it.

- [ ] **Step 1: Write failing test** (if `nearestOf` extracted, test it with fake locations; else write no test and note "StormManager is Bukkit-glue, runtime-verified at 7a").
- [ ] **Step 2: Run, verify fail (or skip).**
- [ ] **Step 3: Implement** `StormManager`.
- [ ] **Step 4: `mvn -q test`, verify pass.**
- [ ] **Step 5: Commit.**

---

### Task 8: SummonItem, TwisterCommand, StormListener, bootstrap wiring

**Files:**
- Create: `src/main/java/org/xpfarm/tuesdaytwister/item/SummonItem.java`
- Create: `src/main/java/org/xpfarm/tuesdaytwister/command/LocationArgs.java`
- Create: `src/main/java/org/xpfarm/tuesdaytwister/command/TwisterCommand.java`
- Create: `src/main/java/org/xpfarm/tuesdaytwister/listener/StormListener.java`
- Modify: `src/main/java/org/xpfarm/tuesdaytwister/TuesdayTwisterPlugin.java`
- Modify: `src/test/java/org/xpfarm/tuesdaytwister/PluginDescriptorTest.java`
- Test: `src/test/java/org/xpfarm/tuesdaytwister/command/LocationArgsTest.java`

**Interfaces:**
- Consumes: `StormManager`, `TwisterConfig`, `Keys`.
- Produces:
  - `SummonItem`: `new SummonItem(Plugin plugin, Keys keys)`. `ItemStack create()` — a `Material.WRITTEN_BOOK` (or `BOOK`) named `"Command Block Book"` (Adventure component, purple), lore hint, PDC `keys.summonItem=1 (BYTE)`. `boolean isSummonItem(ItemStack)`. `void registerRecipe()` — a `ShapedRecipe` (key `keys.summonItem`) gated by `config.recipeEnabled()`; ingredients: book surrounded by e.g. wither skeleton skulls / soul sand echoing the canon (implementer picks an available, sensible recipe). Guard against double-registration on reload.
  - `LocationArgs` (pure): `static Optional<int[]> parseXYZ(String[] args, int from)` → parse three integers at args[from..from+2]; empty if fewer than 3 or non-integer. `static String subcommand(String[] args)` → `args.length==0 ? "" : args[0].toLowerCase(Locale.ROOT)`.
  - `TwisterCommand implements CommandExecutor, TabCompleter`. Subcommands `spawn|despawn|give|list|info|reload` with the permissions from the spec; uses `LocationArgs` for the `spawn x y z` form; default spawn location = sender's location (console must give coords or player). Permission-denied → message. Tab-complete subcommands filtered by permission.
  - `StormListener implements Listener`: `@EventHandler onInteract(PlayerInteractEvent)` — right-click with a summon item + `tuesdaytwister.summon` perm → `manager.spawn(player.getLocation())`, consume one item; cancel the event. `@EventHandler onQuit(PlayerQuitEvent)` — clear any storm target pointing at that player (storm retargets next tick). `@EventHandler onAttack(PrePlayerAttackEntityEvent)` — if `getAttacked()` is an `Interaction` tagged with `keys.core`, find the storm via `keys.stormId`, `storm.damage(config.coreDamagePerHit())`. (If runtime shows `PrePlayerAttackEntityEvent` does not fire for Interaction, fall back to `EntityDamageByEntityEvent`; note this in the report for gate 7a.)
  - `TuesdayTwisterPlugin.onEnable`: `saveDefaultConfig()`, build `Keys`, `TwisterConfig`, `StormManager`; `manager.cleanupOrphans()`; `manager.start()`; register `getCommand("twister").setExecutor/​setTabCompleter(new TwisterCommand(...))`; register `StormListener`; register the summon recipe if enabled. `onDisable`: `manager.shutdown()`. Reload path: `TwisterCommand reload` calls `config.reload(plugin)`.

**PluginDescriptorTest update:** ensure assertions cover the command (`twister`) and both permissions (`tuesdaytwister.summon`, `tuesdaytwister.admin`) that the code now looks up / checks. (They are already asserted from scaffold; confirm they still match.)

- [ ] **Step 1: Write failing tests** in `LocationArgsTest` (pure):
  - `parsesThreeInts`: `parseXYZ(["spawn","10","64","-5"],1)` → present `[10,64,-5]`.
  - `missingCoordsEmpty`: `parseXYZ(["spawn","10"],1)` empty.
  - `nonIntegerEmpty`: `parseXYZ(["spawn","x","y","z"],1)` empty.
  - `subcommandLowercases`: `subcommand(["SPAWN"])=="spawn"`; `subcommand([])==""`.
- [ ] **Step 2: Run, verify fail.**
- [ ] **Step 3: Implement** `LocationArgs`, `SummonItem`, `TwisterCommand`, `StormListener`, and wire `TuesdayTwisterPlugin`.
- [ ] **Step 4: `mvn -q clean verify`, verify all tests pass and the shaded JAR builds.**
- [ ] **Step 5: Commit.**

---

## Self-Review Notes

- Spec coverage: growth (Task 4), tentacles (Task 3), tractor beam + wither sickness (Task 5), consumption→growth + restore (Tasks 2/5), corruption (Task 5), core weak point + death + loot + restore (Tasks 6/7), boss bar (Task 4), skulls (Task 4), relentless tracking + chunk-load (Task 4), roar/ambience (Task 4), commands/permissions/summon item (Task 8), config + reload (Task 1), persistence + orphan cleanup (Tasks 2/7). All KEEP features mapped.
- Deferred features (second form, Bowels arena, symbiont, phases 5–7, multiblock summon) are intentionally absent — do not implement.
- Type consistency: behaviors all implement `StormBehavior.tick(WitherStorm, long)`; `WitherStorm` exposes the accessors behaviors use; `Phase` gates live inside behaviors; `GrowthModel`/`BlockTargeting`/`SnapshotCodec`/`Tentacles`/`LocationArgs` hold the pure logic under test.
- Runtime-only behavior (display rendering, beam pull, block edits, Interaction hit detection, Bedrock rendering) is explicitly out of `mvn verify` scope and verified at gate 7a / the client play-test (gate 12).
