/*
 * TuesdayTwister - the phase-2+ ability that beams, pulls, and withers nearby entities.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.ability;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.xpfarm.tuesdaytwister.config.TwisterConfig;
import org.xpfarm.tuesdaytwister.storm.StormBehavior;
import org.xpfarm.tuesdaytwister.storm.WitherStorm;

/**
 * The tractor beam: from {@link org.xpfarm.tuesdaytwister.config.Phase#STORM} onward the storm fires
 * {@link org.xpfarm.tuesdaytwister.config.Phase#beamCount()} purple particle beams and drags every
 * living thing within {@link TwisterConfig#beamRadius()} toward its centre, wilting them with the
 * {@link PotionEffectType#WITHER} effect. Purely a phase-2+ ability; it returns immediately in phase 1.
 *
 * <p>Pure Bukkit glue (particles, velocities, potion effects), runtime-verified rather than unit
 * tested. The storm's own display rig is never pulled or withered.
 */
public final class TractorBeam implements StormBehavior {

    /** Particle size for the beam's purple dust. */
    private static final float DUST_SIZE = 1.4f;

    /** Spacing (blocks) between dust samples along a beam. */
    private static final double BEAM_STEP = 0.6;

    /** Horizontal spread (radians) between adjacent beams in the fan. */
    private static final double BEAM_SPREAD = Math.toRadians(18.0);

    /** Height (blocks) above centre the beams originate from, roughly at the heads. */
    private static final double ORIGIN_HEIGHT = 1.5;

    private static final Particle.DustOptions PURPLE_DUST =
            new Particle.DustOptions(Color.PURPLE, DUST_SIZE);

    @Override
    public void tick(WitherStorm storm, long tick) {
        if (!storm.phase().tentacles()) {
            return;
        }
        Location center = storm.center();
        World world = storm.world();
        int beams = storm.phase().beamCount();

        drawBeams(storm, world, center, beams);
        pullAndWither(storm, world, center);
    }

    private void drawBeams(WitherStorm storm, World world, Location center, int beams) {
        if (beams <= 0) {
            return;
        }
        TwisterConfig config = storm.config();
        double length = config.beamRadius();
        Location origin = center.clone().add(0.0, ORIGIN_HEIGHT, 0.0);
        Vector aim = aimDirection(storm, origin);

        for (int i = 0; i < beams; i++) {
            double yaw = (i - (beams - 1) / 2.0) * BEAM_SPREAD;
            Vector direction = rotateAroundY(aim, yaw);
            drawBeam(world, origin, direction, length);
        }
    }

    /** The base beam direction: toward the current target if any, otherwise straight down to the ground. */
    private Vector aimDirection(WitherStorm storm, Location origin) {
        if (storm.target() != null) {
            Vector toTarget = storm.target().getLocation().toVector().subtract(origin.toVector());
            if (toTarget.lengthSquared() > 1.0e-6) {
                return toTarget.normalize();
            }
        }
        return new Vector(0.0, -1.0, 0.0);
    }

    private void drawBeam(World world, Location origin, Vector direction, double length) {
        Vector step = direction.clone().multiply(BEAM_STEP);
        Location point = origin.clone();
        int samples = (int) Math.ceil(length / BEAM_STEP);
        for (int i = 0; i < samples; i++) {
            world.spawnParticle(Particle.DUST, point, 1, 0.0, 0.0, 0.0, 0.0, PURPLE_DUST);
            point.add(step);
        }
    }

    private void pullAndWither(WitherStorm storm, World world, Location center) {
        TwisterConfig config = storm.config();
        int radius = config.beamRadius();
        double radiusSquared = (double) radius * radius;
        double pull = config.beamPullStrength();

        for (Entity entity : world.getNearbyEntities(center, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity living) || isStormRig(storm, entity)) {
                continue;
            }
            Location location = living.getLocation();
            if (location.distanceSquared(center) > radiusSquared) {
                continue;
            }
            Vector direction = center.toVector().subtract(location.toVector());
            if (direction.lengthSquared() > 1.0e-6) {
                living.setVelocity(living.getVelocity().add(direction.normalize().multiply(pull)));
            }
            living.addPotionEffect(new PotionEffect(
                    PotionEffectType.WITHER, config.witherDurationTicks(), config.witherAmplifier()));
        }
    }

    /** Rotates a vector around the vertical (Y) axis by {@code angle} radians. */
    private static Vector rotateAroundY(Vector vector, double angle) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        double x = vector.getX() * cos - vector.getZ() * sin;
        double z = vector.getX() * sin + vector.getZ() * cos;
        return new Vector(x, vector.getY(), z);
    }

    private static boolean isStormRig(WitherStorm storm, Entity entity) {
        return entity.getPersistentDataContainer().has(storm.keys().rig, PersistentDataType.STRING);
    }
}
