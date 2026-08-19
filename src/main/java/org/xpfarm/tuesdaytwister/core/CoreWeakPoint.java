/*
 * TuesdayTwister - the phase-3 command-block core: the storm's only vulnerable weak point.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.core;

import org.bukkit.Location;
import org.bukkit.entity.Interaction;
import org.bukkit.persistence.PersistentDataType;
import org.xpfarm.tuesdaytwister.Keys;
import org.xpfarm.tuesdaytwister.storm.StormBehavior;
import org.xpfarm.tuesdaytwister.storm.WitherStorm;

/**
 * The storm's single weak point: an invisible {@link Interaction} hitbox that only exists while the
 * core is exposed in {@link org.xpfarm.tuesdaytwister.config.Phase#DESTROYER}. Attacks on this
 * hitbox are what let a player finally damage the storm — the routing from a hit to
 * {@link WitherStorm#damage(double)} lives in the attack listener (Task 8), which finds the owning
 * storm through the PDC tags stamped here.
 *
 * <p>The hitbox is spawned lazily the first tick the core is exposed, kept parked on the storm's
 * {@code center} each tick, and removed if the core ever stops being exposed or the storm is removed.
 * This class is Bukkit glue (spawn/position/remove of a live entity) verified at runtime; the pure
 * damage/death arithmetic is factored into {@link #applyHit(double, double)} and
 * {@link #isDead(double)} so the death threshold is locked by unit tests.
 */
public final class CoreWeakPoint implements StormBehavior {

    private Interaction hitbox;

    /**
     * Health remaining after a single hit removes {@code perHit}, floored at zero so health never
     * goes negative.
     */
    public static double applyHit(double health, double perHit) {
        return Math.max(0.0, health - perHit);
    }

    /** The death threshold: a storm is dead once its post-hit health has reached zero. */
    public static boolean isDead(double healthAfterHit) {
        return healthAfterHit <= 0.0;
    }

    @Override
    public void tick(WitherStorm storm, long tick) {
        if (!storm.coreExposed()) {
            removeHitbox();
            return;
        }
        if (hitbox == null || !hitbox.isValid()) {
            spawnHitbox(storm);
        }
        if (hitbox != null) {
            hitbox.teleport(storm.center());
        }
    }

    @Override
    public void onRemove(WitherStorm storm) {
        removeHitbox();
    }

    private void spawnHitbox(WitherStorm storm) {
        Keys keys = storm.keys();
        String stormId = storm.id().toString();
        Location center = storm.center();
        hitbox = storm.world().spawn(center, Interaction.class, entity -> {
            entity.setInteractionWidth((float) storm.config().coreHitboxWidth());
            entity.setInteractionHeight((float) storm.config().coreHitboxHeight());
            entity.setResponsive(true);
            entity.getPersistentDataContainer().set(keys.core, PersistentDataType.STRING, stormId);
            entity.getPersistentDataContainer().set(keys.stormId, PersistentDataType.STRING, stormId);
            entity.getPersistentDataContainer().set(keys.rig, PersistentDataType.STRING, stormId);
        });
    }

    private void removeHitbox() {
        if (hitbox != null) {
            hitbox.remove();
            hitbox = null;
        }
    }
}
