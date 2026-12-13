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
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.World;
import org.bukkit.block.Block;

/**
 * The world-restore layer for a single storm: it captures the pre-storm state of every block the
 * storm eats or corrupts and hands them to the restore queue when the storm dies or despawns.
 *
 * <p>Each captured block is keyed by {@code world,x,y,z} so a location is only recorded once (its
 * original state, before the storm touched it). When {@link #persist} is set, new captures are
 * buffered in memory and {@link #flushAsync() flushed} in batches to {@code snapshots/<stormId>.dat}
 * on the background {@link Context#io() writer} — never one synchronous file open per block on the
 * main thread. A server restart can still restore via {@link #findOrphans(File)} /
 * {@link #loadOrphan(Context, UUID)}.
 *
 * <p>The pure line format lives in {@link SnapshotCodec}; the batching and file handling are
 * unit-tested with a temporary directory and an inline executor.
 */
public final class WorldSnapshot {

    private static final String DIR = "snapshots";
    private static final String EXT = ".dat";

    /**
     * Shared collaborators for every snapshot.
     *
     * @param dataFolder the plugin data folder ({@code snapshots/} lives under it)
     * @param log where file problems are reported
     * @param io the ordered background writer
     * @param restorer receives a snapshot on {@link #restore()} (the batched restore queue)
     */
    public record Context(File dataFolder, Logger log, Executor io, Consumer<WorldSnapshot> restorer) {}

    private final Context context;
    private final UUID stormId;
    private final boolean persist;

    /** Original block-data keyed by {@code world,x,y,z}, insertion-ordered for stable restore. */
    private final Map<String, SnapshotCodec.Entry> recorded = new LinkedHashMap<>();

    /** Captures not yet written to disk; only touched on the main thread, swapped out on flush. */
    private List<SnapshotCodec.Entry> pending = new ArrayList<>();

    public WorldSnapshot(Context context, UUID stormId, boolean persist) {
        this.context = context;
        this.stormId = stormId;
        this.persist = persist;
    }

    /**
     * Records a block's current state for later restoration. If this location was already recorded
     * the call is a no-op, so the earliest (pre-storm) state is what gets reverted.
     */
    public void record(Block block) {
        World world = block.getWorld();
        String key = key(world.getName(), block.getX(), block.getY(), block.getZ());
        if (recorded.containsKey(key)) {
            return;
        }
        recordEntry(new SnapshotCodec.Entry(
                world.getName(), block.getX(), block.getY(), block.getZ(),
                block.getBlockData().getAsString()));
    }

    /** Records an already-captured entry (first capture per location wins). */
    void recordEntry(SnapshotCodec.Entry entry) {
        String key = key(entry.world(), entry.x(), entry.y(), entry.z());
        if (recorded.putIfAbsent(key, entry) == null && persist) {
            pending.add(entry);
        }
    }

    /** Hands buffered captures to the background writer as one append. No-op when nothing is pending. */
    public void flushAsync() {
        if (pending.isEmpty()) {
            return;
        }
        List<SnapshotCodec.Entry> batch = pending;
        pending = new ArrayList<>();
        context.io().execute(() -> append(batch));
    }

    /**
     * Flushes outstanding captures, then passes this snapshot to the restore queue, which reverts it
     * in bounded batches and deletes the backing file once every block is back.
     */
    public void restore() {
        flushAsync();
        context.restorer().accept(this);
    }

    /** Returns the number of distinct locations currently recorded. */
    public int size() {
        return recorded.size();
    }

    /** Removes and returns every recorded entry, in capture order, for the restore queue. */
    Collection<SnapshotCodec.Entry> drainEntries() {
        List<SnapshotCodec.Entry> entries = new ArrayList<>(recorded.values());
        recorded.clear();
        pending.clear();
        return entries;
    }

    /** Deletes the backing file, ordered after any queued appends. */
    void deleteFile() {
        if (!persist) {
            return;
        }
        File file = file(context.dataFolder(), stormId);
        context.io().execute(() -> {
            if (file.exists() && !file.delete()) {
                context.log().log(Level.WARNING, "Could not delete snapshot file {0}", file);
            }
        });
    }

    /** Replaces the backing file with just {@code remaining}, so a later run finishes the restore. */
    void persistRemaining(List<SnapshotCodec.Entry> remaining) {
        if (!persist) {
            context.log().warning("Storm " + stormId + " left " + remaining.size()
                    + " block(s) unrestored in unloaded chunks (world-restore.persist-snapshots is off).");
            return;
        }
        File file = file(context.dataFolder(), stormId);
        context.io().execute(() -> write(file, remaining, false));
    }

    /**
     * Lists storm ids whose snapshot files survive on disk (e.g. after a crash or an interrupted
     * restore). Only file stems that parse as a {@link UUID} are returned.
     */
    public static List<UUID> findOrphans(File dataFolder) {
        File dir = new File(dataFolder, DIR);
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
    public static WorldSnapshot loadOrphan(Context context, UUID id) {
        WorldSnapshot snapshot = new WorldSnapshot(context, id, true);
        File file = file(context.dataFolder(), id);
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
                context.log().log(Level.WARNING,
                        "Skipping malformed snapshot line in " + file + ": " + line, ex);
                continue;
            }
            // Already on disk: record without re-queuing for append.
            snapshot.recorded.putIfAbsent(key(entry.world(), entry.x(), entry.y(), entry.z()), entry);
        }
        return snapshot;
    }

    private void append(List<SnapshotCodec.Entry> batch) {
        write(file(context.dataFolder(), stormId), batch, true);
    }

    private static void write(File file, List<SnapshotCodec.Entry> entries, boolean append) {
        try {
            File dir = file.getParentFile();
            if (!dir.exists() && !dir.mkdirs()) {
                throw new IOException("Could not create snapshot directory " + dir);
            }
            boolean fresh = !append || !file.exists();
            StringBuilder sb = new StringBuilder();
            if (fresh) {
                sb.append(SnapshotCodec.FILE_HEADER).append(System.lineSeparator());
            }
            for (SnapshotCodec.Entry entry : entries) {
                sb.append(SnapshotCodec.encode(entry)).append(System.lineSeparator());
            }
            Files.writeString(file.toPath(), sb.toString(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    append ? StandardOpenOption.APPEND : StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not write snapshot " + file, ex);
        }
    }

    private static String key(String world, int x, int y, int z) {
        return world + "," + x + "," + y + "," + z;
    }

    static File file(File dataFolder, UUID id) {
        return new File(new File(dataFolder, DIR), id + EXT);
    }
}
