/*
 * TuesdayTwister - the always-on ability that eats the blocks and mobs around the storm.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.ability;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.persistence.PersistentDataType;
import org.xpfarm.tuesdaytwister.config.TwisterConfig;
import org.xpfarm.tuesdaytwister.storm.StormBehavior;
import org.xpfarm.tuesdaytwister.storm.WitherStorm;
import org.xpfarm.tuesdaytwister.world.BlockGuard;

/**
 * The storm's core feeding behavior: once every {@link TwisterConfig#consumptionIntervalTicks()} it
 * eats up to {@link TwisterConfig#maxBlocksPerCycle()} of the nearest eligible blocks within {@link
 * TwisterConfig#consumptionRadius()} and devours the mobs in the same radius, converting both into
 * growth progress. Running on an interval (rather than every tick) is what decouples growth from the
 * 20&nbsp;TPS tick rate — eating every tick made the storm reach its final phase in seconds.
 *
 * <p>Every block is recorded in the storm's {@link WitherStorm#snapshot()} <em>before</em> it is set
 * to air (with physics disabled) so world-restore can revert it. Eligibility is decided by the pure
 * {@link BlockTargeting#isEdible}; tile entities (furnaces, hoppers, signs, spawners...), unbreakable
 * blocks and protected worlds are excluded by {@link BlockGuard}, and each bite must pass
 * {@link WitherStorm#mayAlter} (a synthetic break event as the summoner). The storm's own display
 * rig is never eaten.
 */
public final class Consumption implements StormBehavior {

    /** Attempts allowed per block actually eaten, bounding vetoed-event work per cycle. */
    private static final int ATTEMPTS_PER_BLOCK = 4;

    /** A candidate block paired with its squared distance to the storm centre, for nearest-first ordering. */
    private record Candidate(Block block, double distanceSquared) {}

    @Override
    public void tick(WitherStorm storm, long tick) {
        // Feed on an interval, not every tick, so growth is paced in real time rather than by TPS.
        if (tick % storm.config().consumptionIntervalTicks() != 0L) {
            return;
        }
        eatBlocks(storm);
        eatMobs(storm);
    }

    private void eatBlocks(WitherStorm storm) {
        TwisterConfig config = storm.config();
        int max = config.maxBlocksPerCycle();
        if (max <= 0) {
            return;
        }
        Location center = storm.center();
        World world = storm.world();
        if (config.protectedWorlds().contains(world.getName())) {
            return;
        }
        int radius = config.consumptionRadius();
        double radiusSquared = (double) radius * radius;
        int cx = center.getBlockX();
        int cy = center.getBlockY();
        int cz = center.getBlockZ();

        List<Candidate> candidates = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (!world.isChunkLoaded((cx + dx) >> 4, (cz + dz) >> 4)) {
                    continue; // never load a chunk just to eat it
                }
                for (int dy = -radius; dy <= radius; dy++) {
                    double distanceSquared = (double) dx * dx + (double) dy * dy + (double) dz * dz;
                    if (distanceSquared > radiusSquared) {
                        continue;
                    }
                    Block block = world.getBlockAt(cx + dx, cy + dy, cz + dz);
                    if (BlockTargeting.isEdible(block.getType(), config.protectedBlocks())
                            && !BlockGuard.isStructurallyProtected(block, config.protectedWorlds())) {
                        candidates.add(new Candidate(block, distanceSquared));
                    }
                }
            }
        }
        candidates.sort((a, b) -> Double.compare(a.distanceSquared(), b.distanceSquared()));

        // Each refused attempt (claim/region veto) costs one synthetic event, so cap the attempts too.
        int maxAttempts = max * ATTEMPTS_PER_BLOCK;
        int eaten = 0;
        int attempts = 0;
        for (Candidate candidate : candidates) {
            if (eaten >= max || attempts >= maxAttempts) {
                break;
            }
            attempts++;
            Block block = candidate.block();
            if (!storm.mayAlter(block)) {
                continue;
            }
            storm.snapshot().record(block);
            block.setType(Material.AIR, false);
            storm.addProgress(config.progressPerBlock());
            eaten++;
        }
    }

    private void eatMobs(WitherStorm storm) {
        TwisterConfig config = storm.config();
        Location center = storm.center();
        int radius = config.consumptionRadius();
        for (Entity entity : storm.world().getNearbyEntities(center, radius, radius, radius)) {
            if (!(entity instanceof Mob mob) || !(entity instanceof LivingEntity)) {
                continue;
            }
            if (isStormRig(storm, entity)) {
                continue;
            }
            mob.remove();
            storm.addProgress(config.progressPerMob());
        }
    }

    private static boolean isStormRig(WitherStorm storm, Entity entity) {
        return entity.getPersistentDataContainer().has(storm.keys().rig, PersistentDataType.STRING);
    }
}
