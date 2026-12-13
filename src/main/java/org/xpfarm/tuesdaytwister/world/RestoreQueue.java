/*
 * TuesdayTwister - the Bukkit side of batched, chunk-aware world restore.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.world;

import java.util.List;
import java.util.function.IntSupplier;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Drives a {@link RestoreBatcher} from a repeating task that exists only while there is queued work:
 * each tick it restores up to {@code world-restore.blocks-per-tick} blocks, never loading a chunk.
 * Blocks in unloaded chunks wait until {@link #onChunkLoad} releases them. On {@link #shutdown()}
 * the remaining loaded work is finished synchronously and anything still waiting is persisted back
 * to the storm's snapshot file so the next startup completes it.
 */
public final class RestoreQueue implements RestoreBatcher.Target {

    private final Plugin plugin;
    private final IntSupplier blocksPerTick;
    private final RestoreBatcher batcher = new RestoreBatcher(this);
    private BukkitTask task;

    public RestoreQueue(Plugin plugin, IntSupplier blocksPerTick) {
        this.plugin = plugin;
        this.blocksPerTick = blocksPerTick;
    }

    /** Queues every block of {@code snapshot}; its file is deleted once all are restored. */
    public void enqueue(WorldSnapshot snapshot) {
        batcher.enqueue(snapshot.drainEntries(), new RestoreBatcher.Job() {
            @Override
            public void completed() {
                snapshot.deleteFile();
            }

            @Override
            public void remaining(List<SnapshotCodec.Entry> entries) {
                snapshot.persistRemaining(entries);
            }
        });
        ensureRunning();
    }

    /** Releases blocks waiting on a chunk that just loaded. Cheap when nothing is parked. */
    public void onChunkLoad(World world, int chunkX, int chunkZ) {
        if (batcher.release(world.getName(), chunkX, chunkZ)) {
            ensureRunning();
        }
    }

    /** Finishes loaded work now and returns parked work to the snapshot files. */
    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        batcher.drainRemaining();
    }

    private void ensureRunning() {
        if (task == null && batcher.hasQueued() && plugin.isEnabled()) {
            task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        }
    }

    private void tick() {
        batcher.process(Math.max(1, blocksPerTick.getAsInt()));
        if (!batcher.hasQueued() && task != null) {
            task.cancel();
            task = null;
        }
    }

    @Override
    public boolean isLoaded(String worldName, int chunkX, int chunkZ) {
        World world = Bukkit.getWorld(worldName);
        return world != null && world.isChunkLoaded(chunkX, chunkZ);
    }

    @Override
    public void apply(SnapshotCodec.Entry e) {
        World world = Bukkit.getWorld(e.world());
        if (world == null) {
            return;
        }
        try {
            world.getBlockAt(e.x(), e.y(), e.z())
                    .setBlockData(Bukkit.createBlockData(e.blockData()), false);
        } catch (IllegalArgumentException ex) {
            plugin.getLogger().log(Level.WARNING, "Skipping unrestorable snapshot entry " + e, ex);
        }
    }
}
