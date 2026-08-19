/*
 * TuesdayTwister - unit tests for the pure command-argument parsing helpers.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.command;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Pure parsing behaviour of {@link LocationArgs}: coordinate parsing and subcommand normalisation. */
final class LocationArgsTest {

    @Test
    void parsesThreeInts() {
        Optional<int[]> parsed = LocationArgs.parseXYZ(new String[] {"spawn", "10", "64", "-5"}, 1);
        assertTrue(parsed.isPresent(), "three integers should parse");
        assertArrayEquals(new int[] {10, 64, -5}, parsed.get());
    }

    @Test
    void missingCoordsEmpty() {
        assertTrue(LocationArgs.parseXYZ(new String[] {"spawn", "10"}, 1).isEmpty(),
                "fewer than three coordinates should yield empty");
    }

    @Test
    void nonIntegerEmpty() {
        assertTrue(LocationArgs.parseXYZ(new String[] {"spawn", "x", "y", "z"}, 1).isEmpty(),
                "non-integer coordinates should yield empty");
    }

    @Test
    void subcommandLowercases() {
        assertEquals("spawn", LocationArgs.subcommand(new String[] {"SPAWN"}));
        assertEquals("", LocationArgs.subcommand(new String[] {}));
    }
}
