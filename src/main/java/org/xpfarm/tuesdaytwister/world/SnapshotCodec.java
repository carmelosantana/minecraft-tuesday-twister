/*
 * TuesdayTwister - pure line codec for world-restore snapshots.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.world;

/**
 * Pure (no Bukkit) codec translating a captured block into a single snapshot-file line and back.
 *
 * <p>Line format is {@code world;x;y;z;blockData}. The block-data field is written last and left
 * verbatim: Bukkit block-data strings carry {@code ,} and {@code [...]} but never {@code ;}, so
 * {@link #decode(String)} splits on only the first four separators (limit 5) to keep it intact.
 */
public final class SnapshotCodec {

    /** First line of every snapshot file; identifies the format version. */
    public static final String FILE_HEADER = "# tuesday-twister snapshot v1";

    private static final char SEP = ';';

    private SnapshotCodec() {}

    /**
     * A single recorded block: its world, coordinates, and the block-data string to restore.
     *
     * @param world the world name
     * @param x block X
     * @param y block Y
     * @param z block Z
     * @param blockData the Bukkit block-data string (e.g. {@code minecraft:oak_stairs[facing=east]})
     */
    public record Entry(String world, int x, int y, int z, String blockData) {}

    /** Encodes an entry to its {@code world;x;y;z;blockData} line. */
    public static String encode(Entry e) {
        return e.world() + SEP + e.x() + SEP + e.y() + SEP + e.z() + SEP + e.blockData();
    }

    /**
     * Decodes a snapshot line back into an {@link Entry}.
     *
     * @throws IllegalArgumentException if the line does not have five fields or the coordinates are
     *     not integers
     */
    public static Entry decode(String line) {
        String[] parts = line.split(String.valueOf(SEP), 5);
        if (parts.length != 5) {
            throw new IllegalArgumentException("Malformed snapshot line (expected 5 fields): " + line);
        }
        try {
            return new Entry(
                    parts[0],
                    Integer.parseInt(parts[1]),
                    Integer.parseInt(parts[2]),
                    Integer.parseInt(parts[3]),
                    parts[4]);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Malformed snapshot line (bad coordinate): " + line, ex);
        }
    }

    /** Returns the header line for a snapshot file; {@code worldName} is documented context only. */
    public static String header(String worldName) {
        return FILE_HEADER;
    }
}
