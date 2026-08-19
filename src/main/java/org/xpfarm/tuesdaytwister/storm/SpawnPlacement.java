/*
 * TuesdayTwister - pure placement math for where a player-summoned storm forms.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.storm;

import org.bukkit.Location;

/**
 * Decides where a <em>player-summoned</em> storm forms, relative to the summoner: {@code distance}
 * blocks ahead in the player's horizontal facing direction and {@code height} blocks up. This keeps
 * the summoner from spawning inside the storm's consumption/tractor radius and being devoured or
 * pulled the instant it appears. A storm placed at explicit command coordinates does not use this —
 * an admin naming a spot means that exact spot.
 *
 * <p>Pure, world-independent math on the origin's coordinates and yaw, so it is unit-tested directly.
 * The returned {@link Location} keeps the origin's world and facing.
 */
public final class SpawnPlacement {

    private SpawnPlacement() {
    }

    /**
     * The offset spawn location for a storm summoned by a player standing at {@code origin}: moved
     * {@code distance} blocks along the origin's horizontal facing direction and {@code height} blocks
     * upward. Bukkit yaw maps to a horizontal heading of {@code (-sin(yaw), 0, cos(yaw))}. A zero
     * {@code distance} and {@code height} returns the origin unchanged (opt-out). The origin is never
     * mutated; a clone is returned.
     */
    public static Location forSummoner(Location origin, double distance, double height) {
        double yawRadians = Math.toRadians(origin.getYaw());
        double dirX = -Math.sin(yawRadians);
        double dirZ = Math.cos(yawRadians);
        Location out = origin.clone();
        out.add(dirX * distance, height, dirZ * distance);
        return out;
    }
}
