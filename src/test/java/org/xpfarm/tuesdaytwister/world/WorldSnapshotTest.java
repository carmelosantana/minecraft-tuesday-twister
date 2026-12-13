/*
 * TuesdayTwister - tests for batched snapshot persistence.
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

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WorldSnapshotTest {

    @TempDir
    Path dataFolder;

    private final List<Runnable> ioQueue = new ArrayList<>();
    private final List<WorldSnapshot> restored = new ArrayList<>();

    private WorldSnapshot.Context context() {
        return new WorldSnapshot.Context(dataFolder.toFile(), Logger.getLogger("test"),
                ioQueue::add, restored::add);
    }

    private void runIo() {
        List<Runnable> tasks = new ArrayList<>(ioQueue);
        ioQueue.clear();
        tasks.forEach(Runnable::run);
    }

    private static SnapshotCodec.Entry entry(int y) {
        return new SnapshotCodec.Entry("world", 1, y, 2, "minecraft:stone");
    }

    @Test
    void capturesAreBufferedAndFlushedAsOneBatch() throws IOException {
        UUID id = UUID.randomUUID();
        WorldSnapshot snapshot = new WorldSnapshot(context(), id, true);
        for (int y = 0; y < 50; y++) {
            snapshot.recordEntry(entry(y));
        }
        snapshot.recordEntry(entry(0)); // duplicate location: first capture wins

        File file = WorldSnapshot.file(dataFolder.toFile(), id);
        assertTrue(ioQueue.isEmpty(), "no per-block file work before a flush");
        assertFalse(file.exists());

        snapshot.flushAsync();
        assertEquals(1, ioQueue.size(), "one background write per flush");
        runIo();

        List<String> lines = Files.readAllLines(file.toPath());
        assertEquals(SnapshotCodec.FILE_HEADER, lines.get(0));
        assertEquals(51, lines.size());

        snapshot.flushAsync();
        assertTrue(ioQueue.isEmpty(), "nothing pending, nothing queued");
    }

    @Test
    void orphanRoundTripAndRemainingRewrite() throws IOException {
        UUID id = UUID.randomUUID();
        WorldSnapshot snapshot = new WorldSnapshot(context(), id, true);
        snapshot.recordEntry(entry(1));
        snapshot.recordEntry(entry(2));
        snapshot.flushAsync();
        runIo();

        assertEquals(List.of(id), WorldSnapshot.findOrphans(dataFolder.toFile()));
        WorldSnapshot orphan = WorldSnapshot.loadOrphan(context(), id);
        assertEquals(2, orphan.size());
        orphan.restore();
        assertEquals(List.of(orphan), restored);
        assertTrue(ioQueue.isEmpty(), "loaded entries are not re-appended");

        orphan.persistRemaining(List.of(entry(2)));
        runIo();
        File file = WorldSnapshot.file(dataFolder.toFile(), id);
        assertEquals(List.of(SnapshotCodec.FILE_HEADER, SnapshotCodec.encode(entry(2))),
                Files.readAllLines(file.toPath()));

        orphan.deleteFile();
        runIo();
        assertFalse(file.exists());
    }

    @Test
    void nonPersistentSnapshotNeverTouchesDisk() {
        WorldSnapshot snapshot = new WorldSnapshot(context(), UUID.randomUUID(), false);
        snapshot.recordEntry(entry(1));
        snapshot.flushAsync();
        snapshot.deleteFile();
        assertTrue(ioQueue.isEmpty());
        assertEquals(1, snapshot.drainEntries().size());
        assertEquals(0, snapshot.size());
    }
}
