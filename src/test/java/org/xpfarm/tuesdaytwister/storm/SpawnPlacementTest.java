/*
 * TuesdayTwister - unit tests for the pure summon-placement math.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.storm;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.bukkit.Location;
import org.junit.jupiter.api.Test;

/**
 * Verifies {@link SpawnPlacement#forSummoner} against Bukkit's yaw convention (0&deg; faces +Z, 90&deg;
 * faces -X), using world-less {@link Location}s so no live server is needed.
 */
final class SpawnPlacementTest {

    private static final double EPS = 1.0e-9;

    /** Yaw 0 faces +Z (south): the storm forms +distance on Z and +height on Y. */
    @Test
    void facingSouthOffsetsAlongPositiveZ() {
        Location origin = new Location(null, 100.0, 64.0, 200.0, 0.0f, 0.0f);
        Location out = SpawnPlacement.forSummoner(origin, 20.0, 12.0);
        assertEquals(100.0, out.getX(), EPS);
        assertEquals(76.0, out.getY(), EPS);
        assertEquals(220.0, out.getZ(), EPS);
    }

    /** Yaw 90 faces -X (west): the storm forms -distance on X. */
    @Test
    void facingWestOffsetsAlongNegativeX() {
        Location origin = new Location(null, 100.0, 64.0, 200.0, 90.0f, 0.0f);
        Location out = SpawnPlacement.forSummoner(origin, 20.0, 12.0);
        assertEquals(80.0, out.getX(), EPS);
        assertEquals(76.0, out.getY(), EPS);
        assertEquals(200.0, out.getZ(), EPS);
    }

    /** Zero distance and height is an opt-out: the coordinates are unchanged. */
    @Test
    void zeroOffsetReturnsSameCoordinates() {
        Location origin = new Location(null, 100.0, 64.0, 200.0, 45.0f, 0.0f);
        Location out = SpawnPlacement.forSummoner(origin, 0.0, 0.0);
        assertEquals(100.0, out.getX(), EPS);
        assertEquals(64.0, out.getY(), EPS);
        assertEquals(200.0, out.getZ(), EPS);
    }

    /** The origin passed in is never mutated; a clone is offset and returned. */
    @Test
    void originIsNotMutated() {
        Location origin = new Location(null, 100.0, 64.0, 200.0, 0.0f, 0.0f);
        SpawnPlacement.forSummoner(origin, 20.0, 12.0);
        assertEquals(100.0, origin.getX(), EPS);
        assertEquals(64.0, origin.getY(), EPS);
        assertEquals(200.0, origin.getZ(), EPS);
    }
}
