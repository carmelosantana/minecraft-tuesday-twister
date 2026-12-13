/*
 * TuesdayTwister - the orchestrator owning the active storms, the cap, the global tick, and cleanup.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.storm;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.xpfarm.tuesdaytwister.Keys;
import org.xpfarm.tuesdaytwister.ability.Consumption;
import org.xpfarm.tuesdaytwister.ability.Corruption;
import org.xpfarm.tuesdaytwister.ability.TractorBeam;
import org.xpfarm.tuesdaytwister.config.Phase;
import org.xpfarm.tuesdaytwister.config.TwisterConfig;
import org.xpfarm.tuesdaytwister.core.CoreWeakPoint;
import org.xpfarm.tuesdaytwister.world.RestoreQueue;
import org.xpfarm.tuesdaytwister.world.SnapshotIo;
import org.xpfarm.tuesdaytwister.world.WorldSnapshot;

/**
 * The orchestrator that owns every live {@link WitherStorm}, enforces the {@link
 * TwisterConfig#maxActiveStorms()} cap, and drives them all from a single repeating task.
 *
 * <p>Storms are held in a concurrency-safe map keyed by id. {@link #spawn(Location)} builds a fully
 * wired storm (rig, snapshot, boss bar, behaviors) or returns empty when the cap is reached;
 * {@link #despawn(WitherStorm)} removes a storm <em>without</em> the death drops (it calls {@link
 * WitherStorm#onRemove()}, never {@link WitherStorm#die()}), optionally restoring the world first;
 * and {@link #tickAll()} — scheduled by the first spawn and cancelled when the last storm goes — advances every storm, runs the death
 * sequence on any that are {@link WitherStorm#dead() dead}, and despawns any flagged for it. All
 * iteration is done over a copied snapshot of the map so a storm removing itself mid-tick never
 * causes a concurrent-modification failure.
 *
 * <p>This class is Bukkit glue and is verified at runtime; the only pure, unit-testable slice is
 * {@link #nearestOf(Collection, Location)} (skipped from unit tests here because its distance math
 * requires live, world-backed {@link Location}s — runtime-verified at gate 7a).
 */
public final class StormManager {

    private final JavaPlugin plugin;
    private final Keys keys;
    private final TwisterConfig config;
    private final Map<UUID, WitherStorm> active = new ConcurrentHashMap<>();

    /** Ticks between batched snapshot flushes to the background writer. */
    private static final long FLUSH_INTERVAL_TICKS = 20L;

    private final SnapshotIo snapshotIo;
    private final RestoreQueue restoreQueue;
    private final WorldSnapshot.Context snapshotContext;

    private BukkitTask task;
    private long tick;

    public StormManager(JavaPlugin plugin, Keys keys, TwisterConfig config) {
        this.plugin = plugin;
        this.keys = keys;
        this.config = config;
        this.snapshotIo = new SnapshotIo(plugin.getLogger());
        this.restoreQueue = new RestoreQueue(plugin, config::restoreBlocksPerTick);
        this.snapshotContext = new WorldSnapshot.Context(
                plugin.getDataFolder(), plugin.getLogger(), snapshotIo, restoreQueue::enqueue);
    }

    /**
     * Builds and registers a new storm centred at {@code center}, or returns {@link Optional#empty()}
     * when the active set is already at the {@link TwisterConfig#maxActiveStorms()} cap (the caller
     * messages the sender). The new storm gets a fresh id, a {@link StormRig}, a {@link WorldSnapshot}
     * whose persistence follows {@link TwisterConfig#persistSnapshots()}, a purple segmented boss bar,
     * and the standard behavior list; the rig is spawned at {@link Phase#SUPER_WITHER} before the
     * storm is added to the active map.
     */
    public Optional<WitherStorm> spawn(Location center) {
        return spawn(center, null);
    }

    /**
     * As {@link #spawn(Location)}, attributing the storm's terrain changes to {@code summonerId}
     * (null for console/command-block spawns): see {@link WitherStorm#mayAlter}.
     */
    public Optional<WitherStorm> spawn(Location center, UUID summonerId) {
        if (active.size() >= config.maxActiveStorms()) {
            return Optional.empty();
        }

        UUID id = UUID.randomUUID();
        StormRig rig = new StormRig(plugin, keys, id);
        WorldSnapshot snapshot = new WorldSnapshot(snapshotContext, id, config.persistSnapshots());
        BossBar bossBar =
                Bukkit.createBossBar("Wither Storm", BarColor.PURPLE, BarStyle.SEGMENTED_10);
        List<StormBehavior> behaviors =
                List.of(new Consumption(), new TractorBeam(), new Corruption(), new CoreWeakPoint());

        WitherStorm storm = new WitherStorm(
                plugin, keys, config, id, center, rig, snapshot, bossBar, behaviors, summonerId);
        rig.spawn(center, Phase.SUPER_WITHER);
        active.put(id, storm);
        start();
        return Optional.of(storm);
    }

    /**
     * Removes a storm without triggering its death drops: optionally reverts the world (when {@link
     * TwisterConfig#restoreOnDespawn()} is set), tears down the boss bar and rig, fans out {@link
     * WitherStorm#onRemove()} to release the forced chunk and behavior resources, and drops the storm
     * from the active map. This is the quiet counterpart to {@link WitherStorm#die()}.
     */
    public void despawn(WitherStorm storm) {
        if (config.restoreOnDespawn()) {
            storm.snapshot().restore();
        }
        storm.bossBar().removeAll();
        storm.rig().remove();
        storm.onRemove();
        active.remove(storm.id());
    }

    /** Despawns every active storm, iterating a copy so removal does not disturb the traversal. */
    public void despawnAll() {
        for (WitherStorm storm : new ArrayList<>(active.values())) {
            despawn(storm);
        }
    }

    /** The nearest active storm to {@code loc}, or empty when none share its world. */
    public Optional<WitherStorm> nearest(Location loc) {
        return Optional.ofNullable(nearestOf(active.values(), loc));
    }

    /** A live view of the active storms. */
    public Collection<WitherStorm> active() {
        return active.values();
    }

    /** The batched world-restore queue (the listener feeds it chunk loads). */
    public RestoreQueue restoreQueue() {
        return restoreQueue;
    }

    /**
     * Schedules the single global tick task ({@link #tickAll()} every tick) if it is not already
     * running. It is started by {@link #spawn} and cancels itself once the last storm is gone, so an
     * idle server pays nothing.
     */
    private void start() {
        if (task != null) {
            return;
        }
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    private void stopIfIdle() {
        if (active.isEmpty() && task != null) {
            task.cancel();
            task = null;
        }
    }

    /**
     * Advances every active storm by one tick, then reaps them: storms that became {@link
     * WitherStorm#dead() dead} run their {@link WitherStorm#die() death sequence} and are removed,
     * while storms flagged for despawn (and not dead) are quietly {@link #despawn(WitherStorm)}ed. All
     * three passes iterate a snapshot copy of the map to stay concurrent-modification safe.
     */
    public void tickAll() {
        tick++;
        List<WitherStorm> storms = new ArrayList<>(active.values());
        for (WitherStorm storm : storms) {
            try {
                storm.tick(tick);
            } catch (Throwable t) {
                // One storm's failure must not stop the others from ticking (nor recur every tick).
                plugin.getLogger().log(java.util.logging.Level.SEVERE,
                        "Storm " + storm.id() + " threw during tick; despawning it.", t);
                safeDespawn(storm);
            }
        }
        for (WitherStorm storm : storms) {
            try {
                if (storm.dead()) {
                    storm.die();
                    active.remove(storm.id());
                } else if (storm.shouldDespawn()) {
                    despawn(storm);
                }
            } catch (Throwable t) {
                // A failing reap must not stop the others from being reaped, nor recur every tick.
                plugin.getLogger().log(java.util.logging.Level.SEVERE,
                        "Storm " + storm.id() + " threw during reap; force-removing it.", t);
                active.remove(storm.id());
            }
        }
        if (tick % FLUSH_INTERVAL_TICKS == 0L) {
            for (WitherStorm storm : active.values()) {
                storm.snapshot().flushAsync();
            }
        }
        stopIfIdle();
    }

    /**
     * Despawns a storm whose tick threw, swallowing any secondary failure from the cleanup itself so
     * the storm is always dropped from the active map (a storm that keeps throwing must not linger and
     * recur every tick). Falls back to a bare map removal if {@link #despawn(WitherStorm)} also throws.
     */
    private void safeDespawn(WitherStorm storm) {
        try {
            despawn(storm);
        } catch (Throwable t) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE,
                    "Cleanup for storm " + storm.id() + " also failed; force-removing it.", t);
            active.remove(storm.id());
        }
    }

    /**
     * Cancels the global tick task and despawns all remaining storms (restoring the world where
     * configured), for a clean plugin disable.
     */
    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        despawnAll();
        // Restore loaded chunks now; parked (unloaded-chunk) work is persisted back to each snapshot
        // file after the writer has drained, so the next startup finishes it.
        restoreQueue.shutdown();
        snapshotIo.close();
    }

    /**
     * On enable, cleans up debris a previous run may have left behind: restores every persisted
     * orphan snapshot ({@link WorldSnapshot#findOrphans(java.io.File)} then {@link
     * WorldSnapshot#loadOrphan(WorldSnapshot.Context, UUID)}, queued for batched restore), and removes any entity in a loaded
     * world still tagged with {@link Keys#rig} (a stranded rig or core part).
     */
    public void cleanupOrphans() {
        for (UUID id : WorldSnapshot.findOrphans(plugin.getDataFolder())) {
            WorldSnapshot.loadOrphan(snapshotContext, id).restore();
        }
        for (World world : plugin.getServer().getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity.getPersistentDataContainer().has(keys.rig, PersistentDataType.STRING)) {
                    entity.remove();
                }
            }
        }
    }

    /**
     * Pure nearest-storm selection: the storm from {@code storms} whose {@link WitherStorm#center()}
     * is closest to {@code loc}, skipping any storm in a different world, or {@code null} when the
     * collection is empty or no storm shares {@code loc}'s world. Extracted for testability, though
     * its {@link Location#distanceSquared(Location)} math needs live, world-backed locations, so it is
     * runtime-verified rather than unit-tested.
     */
    public static WitherStorm nearestOf(Collection<WitherStorm> storms, Location loc) {
        WitherStorm best = null;
        double bestSq = Double.MAX_VALUE;
        for (WitherStorm storm : storms) {
            Location center = storm.center();
            if (center.getWorld() == null || !center.getWorld().equals(loc.getWorld())) {
                continue;
            }
            double sq = center.distanceSquared(loc);
            if (sq < bestSq) {
                bestSq = sq;
                best = storm;
            }
        }
        return best;
    }
}
