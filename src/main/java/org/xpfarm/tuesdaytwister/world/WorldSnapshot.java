/*
 * TuesdayTwister - records eaten/corrupted blocks and reverts them on storm death.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.world;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.plugin.Plugin;

/**
 * The world-restore layer for a single storm: it captures the pre-storm state of every block the
 * storm eats or corrupts and reverts them when the storm dies or despawns.
 *
 * <p>Each captured block is keyed by {@code world,x,y,z} so a location is only recorded once (its
 * original state, before the storm touched it). When {@link #persist} is set, every new capture is
 * appended to {@code snapshots/<stormId>.dat} so a server restart can still restore via
 * {@link #findOrphans(Plugin)} / {@link #loadOrphan(Plugin, UUID)}.
 *
 * <p>This class is Bukkit glue (it calls {@link Bukkit#createBlockData(String)},
 * {@link World#getBlockAt(int, int, int)} and {@link Plugin#getDataFolder()}); the pure line format
 * lives in {@link SnapshotCodec} and is unit-tested there.
 */
public final class WorldSnapshot {

    private static final String DIR = "snapshots";
    private static final String EXT = ".dat";

    private final Plugin plugin;
    private final UUID stormId;
    private final boolean persist;

    /** Original block-data keyed by {@code world,x,y,z}, insertion-ordered for stable restore. */
    private final Map<String, SnapshotCodec.Entry> recorded = new LinkedHashMap<>();

    public WorldSnapshot(Plugin plugin, UUID stormId, boolean persist) {
        this.plugin = plugin;
        this.stormId = stormId;
        this.persist = persist;
    }

    /**
     * Records a block's current state for later restoration. If this location was already recorded
     * the call is a no-op, so the earliest (pre-storm) state is what gets reverted.
     */
    public void record(Block block) {
        World world = block.getWorld();
        String key = world.getName() + "," + block.getX() + "," + block.getY() + "," + block.getZ();
        if (recorded.containsKey(key)) {
            return;
        }
        SnapshotCodec.Entry entry =
                new SnapshotCodec.Entry(
                        world.getName(),
                        block.getX(),
                        block.getY(),
                        block.getZ(),
                        block.getBlockData().getAsString());
        recorded.put(key, entry);
        if (persist) {
            append(entry);
        }
    }

    /**
     * Reverts every recorded block to its captured state, then clears the buffer and deletes the
     * backing file. Restoration passes {@code applyPhysics=false} so reverting one block does not
     * cascade into its neighbours.
     */
    public void restore() {
        for (SnapshotCodec.Entry e : recorded.values()) {
            World world = Bukkit.getWorld(e.world());
            if (world == null) {
                continue;
            }
            world.getBlockAt(e.x(), e.y(), e.z())
                    .setBlockData(Bukkit.createBlockData(e.blockData()), false);
        }
        recorded.clear();
        File file = file(plugin, stormId);
        if (file.exists() && !file.delete()) {
            plugin.getLogger().log(Level.WARNING, "Could not delete snapshot file {0}", file);
        }
    }

    /** Returns the number of distinct locations currently recorded. */
    public int size() {
        return recorded.size();
    }

    /**
     * Lists storm ids whose snapshot files survive on disk (e.g. after a crash). Only file stems
     * that parse as a {@link UUID} are returned.
     */
    public static List<UUID> findOrphans(Plugin plugin) {
        File dir = new File(plugin.getDataFolder(), DIR);
        File[] files = dir.listFiles((d, name) -> name.endsWith(EXT));
        List<UUID> orphans = new ArrayList<>();
        if (files == null) {
            return orphans;
        }
        for (File f : files) {
            String stem = f.getName().substring(0, f.getName().length() - EXT.length());
            try {
                orphans.add(UUID.fromString(stem));
            } catch (IllegalArgumentException ignored) {
                // Not a storm snapshot; skip.
            }
        }
        return orphans;
    }

    /**
     * Loads a persisted snapshot back into memory (with {@code persist=true}) so that calling
     * {@link #restore()} reverts it and removes the file.
     */
    public static WorldSnapshot loadOrphan(Plugin plugin, UUID id) {
        WorldSnapshot snapshot = new WorldSnapshot(plugin, id, true);
        File file = file(plugin, id);
        if (!file.exists()) {
            return snapshot;
        }
        List<String> lines;
        try {
            lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read snapshot " + file, ex);
        }
        for (String line : lines) {
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            SnapshotCodec.Entry entry;
            try {
                entry = SnapshotCodec.decode(line);
            } catch (IllegalArgumentException ex) {
                // One malformed line must not abort loading the whole snapshot (this runs during
                // onEnable -> cleanupOrphans; a throw here would disable the plugin). Skip and continue.
                plugin.getLogger().log(Level.WARNING,
                        "Skipping malformed snapshot line in " + file + ": " + line, ex);
                continue;
            }
            String key = entry.world() + "," + entry.x() + "," + entry.y() + "," + entry.z();
            snapshot.recorded.putIfAbsent(key, entry);
        }
        return snapshot;
    }

    private void append(SnapshotCodec.Entry entry) {
        File file = file(plugin, stormId);
        try {
            File dir = file.getParentFile();
            if (!dir.exists() && !dir.mkdirs()) {
                throw new IOException("Could not create snapshot directory " + dir);
            }
            boolean fresh = !file.exists();
            StringBuilder sb = new StringBuilder();
            if (fresh) {
                sb.append(SnapshotCodec.header(entry.world())).append(System.lineSeparator());
            }
            sb.append(SnapshotCodec.encode(entry)).append(System.lineSeparator());
            Files.writeString(
                    file.toPath(),
                    sb.toString(),
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not append to snapshot " + file, ex);
        }
    }

    private static File file(Plugin plugin, UUID id) {
        return new File(new File(plugin.getDataFolder(), DIR), id + EXT);
    }
}
