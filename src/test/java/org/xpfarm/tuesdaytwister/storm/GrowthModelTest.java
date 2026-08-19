/*
 * TuesdayTwister - tests for the pure growth/phase/boss-bar math.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.storm;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.xpfarm.tuesdaytwister.config.Phase;

class GrowthModelTest {

    private static final double P2 = 60.0;
    private static final double P3 = 180.0;
    private static final double MAX_HEALTH = 400.0;

    @Test
    void phaseBoundaries() {
        assertEquals(Phase.SUPER_WITHER, GrowthModel.phaseFor(0, P2, P3));
        assertEquals(Phase.STORM, GrowthModel.phaseFor(60, P2, P3));
        assertEquals(Phase.STORM, GrowthModel.phaseFor(179, P2, P3));
        assertEquals(Phase.DESTROYER, GrowthModel.phaseFor(180, P2, P3));
        assertEquals(Phase.DESTROYER, GrowthModel.phaseFor(500, P2, P3));
    }

    @Test
    void growthFractionWithinPhase() {
        assertEquals(0.5, GrowthModel.growthFraction(30, Phase.SUPER_WITHER, P2, P3), 1e-9);
        assertEquals(0.5, GrowthModel.growthFraction(120, Phase.STORM, P2, P3), 1e-9);
        assertEquals(1.0, GrowthModel.growthFraction(999, Phase.DESTROYER, P2, P3), 1e-9);
    }

    @Test
    void growthFractionGuardsZeroSpan() {
        assertEquals(1.0, GrowthModel.growthFraction(60, Phase.STORM, 60, 60), 1e-9);
    }

    @Test
    void bossBarPhase3TracksHealth() {
        assertEquals(0.5, GrowthModel.bossBarProgress(Phase.DESTROYER, 180, P2, P3, 200, MAX_HEALTH), 1e-9);
    }

    @Test
    void bossBarPreExposureTracksProgress() {
        assertEquals(0.5, GrowthModel.bossBarProgress(Phase.STORM, 90, P2, P3, 400, MAX_HEALTH), 1e-9);
    }
}
