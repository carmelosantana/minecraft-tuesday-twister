/*
 * TuesdayTwister - tests for the pure core weak-point damage/death math.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CoreWeakPointTest {

    @Test
    void applyHitReduces() {
        assertEquals(390.0, CoreWeakPoint.applyHit(400, 10), 1e-9);
    }

    @Test
    void applyHitFloorsAtZero() {
        assertEquals(0.0, CoreWeakPoint.applyHit(5, 10), 1e-9);
    }

    @Test
    void isDeadAtZero() {
        assertTrue(CoreWeakPoint.isDead(0));
        assertFalse(CoreWeakPoint.isDead(0.5));
    }
}
