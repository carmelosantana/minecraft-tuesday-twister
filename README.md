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
