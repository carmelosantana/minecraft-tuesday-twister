/*
 * TuesdayTwister - the phase-2+ ability that corrupts the terrain around the storm outward in rings.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.ability;

import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.xpfarm.tuesdaytwister.config.TwisterConfig;
import org.xpfarm.tuesdaytwister.storm.StormBehavior;
import org.xpfarm.tuesdaytwister.storm.WitherStorm;

/**
 * The corruption aura: from {@link org.xpfarm.tuesdaytwister.config.Phase#STORM} onward the storm
 * slowly rots the surrounding terrain, converting the surface block of each column through the
 * configured {@link TwisterConfig#corruptionPalette()} one step at a time. It works one concentric
 * ring per {@link #ADVANCE_INTERVAL_TICKS}, expanding outward to {@link TwisterConfig#corruptionRadius()}
 * and then wrapping back to the innermost ring so already-corrupted columns advance further through
 * the palette on the next pass.
 *
 * <p>Every surface block is recorded in the storm's {@link WitherStorm#snapshot()} <em>before</em> it
 * is converted (physics disabled) so world-restore can revert it. Air and bedrock columns are skipped.
 */
public final class Corruption implements StormBehavior {

    /** Ticks between successive rings, so corruption creeps outward rather than snapping to full radius. */
    private static final long ADVANCE_INTERVAL_TICKS = 10L;

    /** The radius of the ring corrupted on the next advance; grows outward then wraps to 1. */
    private int ring = 1;

    @Override
    public void tick(WitherStorm storm, long tick) {
        if (!storm.phase().corrupts()) {
            return;
        }
        if (tick % ADVANCE_INTERVAL_TICKS != 0L) {
            return;
        }
        TwisterConfig config = storm.config();
        int radius = config.corruptionRadius();
        List<Material> palette = config.corruptionPalette();
        Location center = storm.center();
        World world = storm.world();
        int cx = center.getBlockX();
        int cz = center.getBlockZ();

        for (int dx = -ring; dx <= ring; dx++) {
            for (int dz = -ring; dz <= ring; dz++) {
                if ((int) Math.round(Math.sqrt((double) dx * dx + (double) dz * dz)) != ring) {
                    continue;
                }
                corruptColumn(storm, world, cx + dx, cz + dz, palette);
            }
        }

        ring++;
        if (ring > radius) {
            ring = 1;
        }
    }

    private void corruptColumn(WitherStorm storm, World world, int x, int z, List<Material> palette) {
        Block surface = world.getHighestBlockAt(x, z);
        Material current = surface.getType();
        if (current.isAir() || current == Material.BEDROCK) {
            return;
        }
        // Never corrupt protected blocks, nor tile entities / containers (chests, barrels, shulker
        // boxes, signs, spawners, etc.), whose NBT the BlockData snapshot cannot capture or restore.
        if (storm.config().protectedBlocks().contains(current)
                || surface.getState() instanceof org.bukkit.block.TileState) {
            return;
        }
        Material next = BlockTargeting.nextCorruption(current, palette);
        if (next == current) {
            return;
        }
        storm.snapshot().record(surface);
        surface.setType(next, false);
    }
}
