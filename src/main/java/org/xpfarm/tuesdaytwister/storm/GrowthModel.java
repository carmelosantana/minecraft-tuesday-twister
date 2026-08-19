/*
 * TuesdayTwister - pure math mapping growth progress to phase, intra-phase fill, and boss-bar level.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.storm;

import org.xpfarm.tuesdaytwister.config.Phase;

/**
 * The pure growth mathematics of the storm, factored out of {@link WitherStorm} so it can be unit
 * tested without a live server. All methods are static and side-effect free: they map an accumulated
 * growth {@code progress} (plus the two phase thresholds and current health) onto the storm's phase,
 * its intra-phase growth fraction, and the value shown on the boss bar.
 */
public final class GrowthModel {

    private GrowthModel() {
    }

    /**
     * The phase for a given growth {@code progress}: {@link Phase#SUPER_WITHER} below {@code p2},
     * {@link Phase#STORM} in {@code [p2, p3)}, and {@link Phase#DESTROYER} at {@code >= p3}.
     */
    public static Phase phaseFor(double progress, double p2, double p3) {
        if (progress >= p3) {
            return Phase.DESTROYER;
        }
        if (progress >= p2) {
            return Phase.STORM;
        }
        return Phase.SUPER_WITHER;
    }

    /**
     * How far the storm has grown within its current phase, as a fraction clamped to {@code 0..1}:
     * phase 1 fills {@code progress/p2}, phase 2 fills {@code (progress-p2)/(p3-p2)}, and phase 3 is
     * always fully grown ({@code 1.0}). A zero-width span ({@code p2==p3}) is treated as full rather
     * than dividing by zero.
     */
    public static double growthFraction(double progress, Phase phase, double p2, double p3) {
        return switch (phase) {
            case SUPER_WITHER -> p2 <= 0 ? 1.0 : clamp01(progress / p2);
            case STORM -> {
                double span = p3 - p2;
                yield span <= 0 ? 1.0 : clamp01((progress - p2) / span);
            }
            case DESTROYER -> 1.0;
        };
    }

    /**
     * The value to show on the boss bar. Before the core is exposed (phases 1 and 2) the bar tracks
     * overall growth toward exposure, {@code min(progress/p3, 1)}; once exposed (phase 3) it tracks
     * the storm's remaining health, {@code health/maxHealth}. The result is clamped to {@code 0..1}.
     */
    public static double bossBarProgress(Phase phase, double progress, double p2, double p3,
            double health, double maxHealth) {
        if (phase == Phase.DESTROYER) {
            return maxHealth <= 0 ? 0.0 : clamp01(health / maxHealth);
        }
        return p3 <= 0 ? 1.0 : clamp01(progress / p3);
    }

    private static double clamp01(double value) {
        if (value < 0.0) {
            return 0.0;
        }
        return Math.min(value, 1.0);
    }
}
