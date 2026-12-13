/*
 * TuesdayTwister - tests for bounded, chunk-aware restore scheduling.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RestoreBatcherTest {

    /** Fake world: a set of loaded chunks and a log of applied entries. */
    private static final class FakeTarget implements RestoreBatcher.Target {
        final Set<String> loaded = new HashSet<>();
        final List<SnapshotCodec.Entry> applied = new ArrayList<>();
        int loadedChecks;

        @Override
        public boolean isLoaded(String world, int chunkX, int chunkZ) {
            loadedChecks++;
            return loaded.contains(world + ":" + chunkX + ":" + chunkZ);
        }

        @Override
        public void apply(SnapshotCodec.Entry entry) {
            applied.add(entry);
        }
    }

    private static final class RecordingJob implements RestoreBatcher.Job {
        boolean completed;
        List<SnapshotCodec.Entry> remaining;

        @Override
        public void completed() {
            completed = true;
        }

        @Override
        public void remaining(List<SnapshotCodec.Entry> entries) {
            remaining = entries;
        }
    }

    private static List<SnapshotCodec.Entry> entries(int n, int x) {
        List<SnapshotCodec.Entry> list = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            list.add(new SnapshotCodec.Entry("world", x, i, 0, "minecraft:stone"));
        }
        return list;
    }

    @Test
    void processIsBoundedByBudget() {
        FakeTarget target = new FakeTarget();
        target.loaded.add("world:0:0");
        RestoreBatcher batcher = new RestoreBatcher(target);
        RecordingJob job = new RecordingJob();
        batcher.enqueue(entries(1000, 0), job);

        assertEquals(100, batcher.process(100));
        assertEquals(100, target.applied.size());
        assertFalse(job.completed);

        while (batcher.hasQueued()) {
            batcher.process(100);
        }
        assertEquals(1000, target.applied.size());
        assertTrue(job.completed);
    }

    @Test
    void unloadedChunksAreParkedUntilLoaded() {
        FakeTarget target = new FakeTarget();
        target.loaded.add("world:0:0");
        RestoreBatcher batcher = new RestoreBatcher(target);
        RecordingJob job = new RecordingJob();
        List<SnapshotCodec.Entry> all = new ArrayList<>(entries(3, 0));
        all.addAll(entries(2, 100)); // chunk 6, not loaded
        batcher.enqueue(all, job);

        batcher.process(50);
        assertEquals(3, target.applied.size());
        assertEquals(2, batcher.parkedCount());
        assertFalse(batcher.hasQueued());
        assertFalse(job.completed);

        assertFalse(batcher.release("world", 1, 1));
        target.loaded.add("world:6:0");
        assertTrue(batcher.release("world", 6, 0));
        batcher.process(50);
        assertEquals(5, target.applied.size());
        assertTrue(job.completed);
    }

    @Test
    void shutdownHandsParkedEntriesBack() {
        FakeTarget target = new FakeTarget();
        target.loaded.add("world:0:0");
        RestoreBatcher batcher = new RestoreBatcher(target);
        RecordingJob job = new RecordingJob();
        List<SnapshotCodec.Entry> all = new ArrayList<>(entries(3, 0));
        all.addAll(entries(2, 100));
        batcher.enqueue(all, job);

        batcher.drainRemaining();
        assertEquals(3, target.applied.size());
        assertFalse(job.completed);
        assertEquals(entries(2, 100), job.remaining);
        assertEquals(0, batcher.parkedCount());
    }

    @Test
    void emptySnapshotCompletesImmediately() {
        RestoreBatcher batcher = new RestoreBatcher(new FakeTarget());
        RecordingJob job = new RecordingJob();
        batcher.enqueue(List.of(), job);
        assertTrue(job.completed);
    }
}
