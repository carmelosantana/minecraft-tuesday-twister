/*
 * TuesdayTwister - a pluggable per-tick storm ability, phase-gated by the behavior itself.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.storm;

/**
 * One pluggable ability of a {@link WitherStorm} (a tractor beam, block consumption, corruption
 * aura, and so on). A storm holds an ordered list of behaviors and ticks every one of them each
 * tick; a behavior that only applies from a certain phase self-gates by checking
 * {@link WitherStorm#phase()}, so the storm's tick loop stays decoupled from any specific ability.
 */
public interface StormBehavior {

    /**
     * Advances this behavior by one tick for {@code storm}. Implementations should return quickly
     * when their phase gate is not met. {@code tick} is the shared monotonic tick counter, useful
     * for behaviors that act on an interval.
     */
    void tick(WitherStorm storm, long tick);

    /** Called once when the storm is being removed, so a behavior can release any resources. */
    default void onRemove(WitherStorm storm) {
    }
}
