/*
 * TuesdayTwister - unit tests for the pure snapshot line codec.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * Exercises {@link SnapshotCodec}, the pure (no Bukkit) encode/decode of snapshot lines. Block-data
 * strings carry {@code ,} and {@code [...]} but never {@code ;}, so decode must split on only the
 * first four separators.
 */
final class SnapshotCodecTest {

    @Test
    void roundTrip() {
        SnapshotCodec.Entry e =
                new SnapshotCodec.Entry("world", 1, -60, 3, "minecraft:oak_stairs[facing=east,half=top]");
        assertEquals(e, SnapshotCodec.decode(SnapshotCodec.encode(e)));
    }

    @Test
    void decodeSplitsOnlyFirstFour() {
        String blockData = "minecraft:oak_stairs[facing=east,half=top,waterlogged=false]";
        SnapshotCodec.Entry e = new SnapshotCodec.Entry("nether", 10, 64, -20, blockData);
        SnapshotCodec.Entry decoded = SnapshotCodec.decode(SnapshotCodec.encode(e));
        assertEquals(blockData, decoded.blockData());
        assertEquals(e, decoded);
    }

    @Test
    void malformedThrows() {
        assertThrows(IllegalArgumentException.class, () -> SnapshotCodec.decode("only;three;parts"));
    }
}
