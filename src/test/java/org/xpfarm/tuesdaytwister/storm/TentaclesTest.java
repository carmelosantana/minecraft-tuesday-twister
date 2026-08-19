/*
 * TuesdayTwister - tests for the pure tentacle-segment offset math.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.storm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class TentaclesTest {

    @Test
    void firstSegmentIsBelowCenter() {
        assertTrue(Tentacles.segmentOffset(0, 4, 0, 8).y < 0);
    }

    @Test
    void deeperSegmentIsLower() {
        assertTrue(Tentacles.segmentOffset(3, 4, 0, 8).y < Tentacles.segmentOffset(0, 4, 0, 8).y);
    }

    @Test
    void swayIsDeterministic() {
        assertEquals(Tentacles.segmentOffset(0, 4, 0, 8), Tentacles.segmentOffset(0, 4, 0, 8));
    }

    @Test
    void swayChangesWithTick() {
        Vector3f a = Tentacles.segmentOffset(0, 4, 0, 8);
        Vector3f b = Tentacles.segmentOffset(0, 4, 10, 8);
        assertNotEquals(a, b);
    }
}
