/*
 * TuesdayTwister - pure, bounded, chunk-aware scheduling of world-restore writes.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.world;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Spreads world restoration across ticks. Snapshots are enqueued as {@link Job}s; each call to
 * {@link #process(int)} examines at most {@code budget} entries. An entry whose chunk is not loaded
 * is <em>parked</em> under its chunk (never force-loaded) and re-queued by {@link #release} when that
 * chunk loads. A job is {@link Job#completed() completed} once every entry has been applied; on
 * shutdown, {@link #drainRemaining()} hands each unfinished job its parked entries so they can be
 * persisted and finished on a later run.
 *
 * <p>Pure (no Bukkit): the world is reached through {@link Target}, so the scheduling is unit-tested.
 */
public final class RestoreBatcher {

    /** The world-facing side: chunk-loaded checks and the actual block write. */
    public interface Target {
        boolean isLoaded(String world, int chunkX, int chunkZ);

        void apply(SnapshotCodec.Entry entry);
    }

    /** Callbacks for one enqueued snapshot. */
    public interface Job {
        /** Every entry has been applied. */
        void completed();

        /** Shutdown with entries still waiting on unloaded chunks; persist them for next run. */
        void remaining(List<SnapshotCodec.Entry> entries);
    }

    /** A chunk coordinate in a named world. */
    public record ChunkKey(String world, int x, int z) {
        static ChunkKey of(SnapshotCodec.Entry e) {
            return new ChunkKey(e.world(), e.x() >> 4, e.z() >> 4);
        }
    }

    private static final class JobState {
        final Job job;
        int outstanding;

        JobState(Job job, int outstanding) {
            this.job = job;
            this.outstanding = outstanding;
        }
    }

    private record Task(SnapshotCodec.Entry entry, JobState state) {}

    private final Target target;
    private final ArrayDeque<Task> queue = new ArrayDeque<>();
    private final Map<ChunkKey, List<Task>> parked = new HashMap<>();

    public RestoreBatcher(Target target) {
        this.target = target;
    }

    /** Queues every entry of a snapshot; an empty snapshot completes immediately. */
    public void enqueue(Collection<SnapshotCodec.Entry> entries, Job job) {
        if (entries.isEmpty()) {
            job.completed();
            return;
        }
        JobState state = new JobState(job, entries.size());
        for (SnapshotCodec.Entry entry : entries) {
            queue.add(new Task(entry, state));
        }
    }

    /**
     * Examines up to {@code budget} queued entries: applies those in loaded chunks and parks the rest.
     *
     * @return the number of entries examined
     */
    public int process(int budget) {
        int examined = 0;
        while (examined < budget && !queue.isEmpty()) {
            Task task = queue.poll();
            examined++;
            ChunkKey key = ChunkKey.of(task.entry());
            if (!target.isLoaded(key.world(), key.x(), key.z())) {
                parked.computeIfAbsent(key, k -> new ArrayList<>()).add(task);
                continue;
            }
            target.apply(task.entry());
            if (--task.state().outstanding == 0) {
                task.state().job.completed();
            }
        }
        return examined;
    }

    /**
     * Moves the entries parked under a chunk that just loaded back onto the queue.
     *
     * @return true when anything was released (the caller should make sure processing runs)
     */
    public boolean release(String world, int chunkX, int chunkZ) {
        if (parked.isEmpty()) {
            return false;
        }
        List<Task> tasks = parked.remove(new ChunkKey(world, chunkX, chunkZ));
        if (tasks == null) {
            return false;
        }
        queue.addAll(tasks);
        return true;
    }

    /** Whether there is queued (not parked) work. */
    public boolean hasQueued() {
        return !queue.isEmpty();
    }

    /** Number of entries waiting on unloaded chunks. */
    public int parkedCount() {
        int n = 0;
        for (List<Task> tasks : parked.values()) {
            n += tasks.size();
        }
        return n;
    }

    /**
     * Shutdown path: processes every queued entry (unbounded), then hands each unfinished job its
     * parked entries via {@link Job#remaining(List)} and clears all state.
     */
    public void drainRemaining() {
        process(Integer.MAX_VALUE);
        Map<JobState, List<SnapshotCodec.Entry>> byJob = new IdentityHashMap<>();
        for (List<Task> tasks : parked.values()) {
            for (Task task : tasks) {
                byJob.computeIfAbsent(task.state(), s -> new ArrayList<>()).add(task.entry());
            }
        }
        parked.clear();
        for (Map.Entry<JobState, List<SnapshotCodec.Entry>> e : byJob.entrySet()) {
            e.getKey().job.remaining(e.getValue());
        }
    }
}
