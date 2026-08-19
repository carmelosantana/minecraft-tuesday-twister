/*
 * TuesdayTwister - the three growth phases of the Wither Storm.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.config;

/**
 * The storm's growth phases. Each phase fixes its display level, how many tractor beams fire, and
 * which behaviours (tentacles, corruption aura, exposed core) are active.
 */
public enum Phase {

    SUPER_WITHER(1, 0, false, false, false),
    STORM(2, 1, true, true, false),
    DESTROYER(3, 3, true, true, true);

    private final int level;
    private final int beamCount;
    private final boolean tentacles;
    private final boolean corrupts;
    private final boolean coreExposed;

    Phase(int level, int beamCount, boolean tentacles, boolean corrupts, boolean coreExposed) {
        this.level = level;
        this.beamCount = beamCount;
        this.tentacles = tentacles;
        this.corrupts = corrupts;
        this.coreExposed = coreExposed;
    }

    public int level() {
        return level;
    }

    public int beamCount() {
        return beamCount;
    }

    public boolean tentacles() {
        return tentacles;
    }

    public boolean corrupts() {
        return corrupts;
    }

    public boolean coreExposed() {
        return coreExposed;
    }

    /** Returns the phase whose {@link #level()} matches, defaulting to {@link #SUPER_WITHER}. */
    public static Phase fromLevel(int level) {
        for (Phase phase : values()) {
            if (phase.level == level) {
                return phase;
            }
        }
        return SUPER_WITHER;
    }

    /** The next phase up, saturating at {@link #DESTROYER}. */
    public Phase next() {
        return this == DESTROYER ? DESTROYER : values()[ordinal() + 1];
    }
}
