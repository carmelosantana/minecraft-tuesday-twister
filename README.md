# TuesdayTwister

A Paper plugin that summons an on-brand replica of the original **Wither Storm** from
*Minecraft: Story Mode* as a killable raid boss — built entirely server-side, so it works on
vanilla Java and Bedrock clients with no resource pack.

Running on **`play.xpfarm.org`** (Java and Bedrock, via Geyser + Floodgate).

## What it does

Summon a Wither Storm and it comes to life: a dark, three-headed mass with glowing purple eyes that
**grows** over time and by **devouring** nearby terrain and mobs. As it grows it sprouts writhing
**tentacles** and **tractor beams** that pull in blocks, mobs, and players (inflicting Wither
Sickness), corrupts the ground around it, and relentlessly hunts the nearest player. It is defeated
only by destroying its exposed **command-block core**.

World damage is real but **auto-restored** — every block the storm eats or corrupts is snapshotted
and reverted when the storm dies or is despawned.

### Protection

- **Containers and tile entities are never touched** — chests, furnaces, hoppers, signs, spawners
  and every other block entity are skipped by eating, corruption and skull craters, as are
  unbreakable blocks (bedrock, barriers, portal frames, command blocks...).
- **Claims are honoured.** A storm summoned by a player only changes blocks that player could
  break: each change fires a cancellable block-break event as the summoner, so claim/region plugins
  can veto it. While the summoner is offline the storm leaves terrain alone. Console spawns skip
  this check.
- **`protection.protected-worlds`** lists worlds where the storm never modifies terrain.
- **Restore is bounded**: `world-restore.blocks-per-tick` (default 256) blocks per tick, and blocks
  in unloaded chunks wait for their chunk to load instead of force-loading it. Snapshot captures are
  written to disk in batches off the main thread.

### Growth phases (v1)

1. **Super-Wither** — compact, three heads, fires amplified wither skulls, slow absorption.
2. **The Storm** — larger, tentacles emerge, one tractor beam, corruption aura begins.
3. **Destroyer** — massive, three tractor beams, roars to the whole server, chases fast, and its
   command-block core becomes exposed and attackable.

## Commands

`/twister` (alias `/tuesdaytwister`)

| Subcommand | Permission | Effect |
|---|---|---|
| `spawn [player\|x y z] [world]` | `tuesdaytwister.summon` | Summon a storm |
| `despawn [all]` | `tuesdaytwister.admin` | Remove nearest / all storms and restore the world |
| `give [player]` | `tuesdaytwister.summon` | Get the Command Block Book summon item |
| `list` | `tuesdaytwister.admin` | List active storms |
| `info` | `tuesdaytwister.summon` | Status of the nearest storm |
| `reload` | `tuesdaytwister.admin` | Reload the configuration |

## Permissions

| Node | Default | Gates |
|---|---|---|
| `tuesdaytwister.summon` | op | Summon, give, info, and using the Command Block Book |
| `tuesdaytwister.admin` | op | Despawn, list, reload |

## Building

Requires Java 25 and Maven. Builds against Paper 26.1.2.

```bash
mvn --batch-mode --no-transfer-progress clean verify
```

The releasable JAR is `target/tuesday-twister-<version>.jar`.

## License

AGPL-3.0-or-later. See [LICENSE](LICENSE).
