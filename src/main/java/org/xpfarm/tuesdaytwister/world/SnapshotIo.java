/*
 * TuesdayTwister - the single ordered background writer for snapshot files.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.world;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * One daemon thread that runs snapshot file work (appends, rewrites, deletes) off the main thread in
 * submission order, so a delete can never overtake the appends queued before it. After {@link
 * #close()} — which waits for queued work — tasks run inline on the caller, so a plugin-disable
 * flush is synchronous and ordered after everything already queued.
 */
public final class SnapshotIo implements java.util.concurrent.Executor {

    private final Logger log;
    private final ExecutorService executor;
    private volatile boolean closed;

    public SnapshotIo(Logger log) {
        this.log = log;
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "TuesdayTwister-snapshot-io");
            t.setDaemon(true);
            return t;
        });
    }

    @Override
    public void execute(Runnable task) {
        if (!closed) {
            try {
                executor.execute(() -> runLogged(task));
                return;
            } catch (RejectedExecutionException ignored) {
                // Raced with close(); fall through and run inline.
            }
        }
        runLogged(task);
    }

    /** Stops accepting background work and waits (bounded) for what is already queued. */
    public void close() {
        closed = true;
        executor.shutdown();
        try {
            if (!executor.awaitTermination(30, TimeUnit.SECONDS)) {
                log.warning("Snapshot writer did not finish within 30s; some snapshot lines may be lost.");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private void runLogged(Runnable task) {
        try {
            task.run();
        } catch (RuntimeException ex) {
            log.log(Level.SEVERE, "Snapshot file operation failed", ex);
        }
    }
}
