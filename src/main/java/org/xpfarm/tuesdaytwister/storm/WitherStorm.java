/*
 * TuesdayTwister - the per-storm state machine tying phase, growth, targeting, rig, and behaviors.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.storm;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.entity.WitherSkull;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;
import org.xpfarm.tuesdaytwister.Keys;
import org.xpfarm.tuesdaytwister.config.Phase;
import org.xpfarm.tuesdaytwister.config.TwisterConfig;
import org.xpfarm.tuesdaytwister.world.BlockGuard;
import org.xpfarm.tuesdaytwister.world.WorldSnapshot;

/**
 * A single live Wither Storm: the aggregate that ties together its {@link Phase}, growth progress,
 * health, target tracking, the {@link StormRig} that draws it, its {@link WorldSnapshot}, the
 * {@link BossBar}, and an ordered list of pluggable {@link StormBehavior}s, and advances all of them
 * once per {@link #tick(long)}.
 *
 * <p>The storm is <em>damage immune</em> until its core is exposed in {@link Phase#DESTROYER}:
 * {@link #damage(double)} only reduces health once {@link #coreExposed()} is true. Growth is driven
 * by {@link #progress} accumulating over time (and, via behaviors, from blocks eaten and mobs
 * killed); the pure math turning progress into phase, intra-phase fill, and the boss-bar value lives
 * in {@link GrowthModel}. This class is Bukkit glue (it moves through the world, targets players,
 * fires {@link WitherSkull}s, and manages boss-bar viewers) and is verified at runtime rather than by
 * unit tests.
 */
public final class WitherStorm {

    /** Radius (blocks) within which players see the storm's boss bar. */
    private static final double BOSS_BAR_RANGE = 128.0;

    /** Upward speed cap (blocks/tick) applied when easing the storm toward its target's eye height. */
    private static final double VERTICAL_EASE = 0.05;

    private final Plugin plugin;
    private final Keys keys;
    private final TwisterConfig config;
    private final UUID id;
    private final StormRig rig;
    private final WorldSnapshot snapshot;
    private final BossBar bossBar;
    private final List<StormBehavior> behaviors;
    /** The player who summoned this storm, or null for an unattributed (console/command) spawn. */
    private final UUID summonerId;

    private final double maxHealth;
    private final double p2;
    private final double p3;
    private final long graceTicks;

    private Location center;
    private Phase phase;
    private Player target;
    private double health;
    private double progress;

    private long ticksAlive;
    private int ticksWithoutTarget;
    private boolean shouldDespawn;
    private boolean died;
    private Chunk forcedChunk;

    public WitherStorm(Plugin plugin, Keys keys, TwisterConfig config, UUID id, Location center,
            StormRig rig, WorldSnapshot snapshot, BossBar bossBar, List<StormBehavior> behaviors,
            UUID summonerId) {
        this.plugin = plugin;
        this.keys = keys;
        this.config = config;
        this.id = id;
        this.center = center.clone();
        this.rig = rig;
        this.snapshot = snapshot;
        this.bossBar = bossBar;
        this.behaviors = new ArrayList<>(behaviors);
        this.summonerId = summonerId;
        this.maxHealth = config.health();
        this.health = config.health();
        this.p2 = config.phase2Threshold();
        this.p3 = config.phase3Threshold();
        this.graceTicks = (long) config.spawnGraceSeconds() * 20L;
        this.progress = 0.0;
        this.phase = GrowthModel.phaseFor(progress, p2, p3);
    }

    // --- Accessors (behaviors read these) -------------------------------------------------------

    public UUID id() {
        return id;
    }

    public World world() {
        return center.getWorld();
    }

    /** The storm's current center, as a defensive clone. */
    public Location center() {
        return center.clone();
    }

    public Phase phase() {
        return phase;
    }

    public Player target() {
        return target;
    }

    public TwisterConfig config() {
        return config;
    }

    public WorldSnapshot snapshot() {
        return snapshot;
    }

    public StormRig rig() {
        return rig;
    }

    public Plugin plugin() {
        return plugin;
    }

    public Keys keys() {
        return keys;
    }

    public double health() {
        return health;
    }

    public double progress() {
        return progress;
    }

    /** True only in {@link Phase#DESTROYER}, when the core is exposed and can take damage. */
    public boolean coreExposed() {
        return phase.coreExposed();
    }

    /** The boss bar backing this storm, for the manager to hide/show or dispose on removal. */
    public BossBar bossBar() {
        return bossBar;
    }

    /** The behaviors driving this storm, so the manager can fire {@link StormBehavior#onRemove}. */
    public List<StormBehavior> behaviors() {
        return behaviors;
    }

    /** The summoning player's id, or null when the storm was spawned by the console or a command block. */
    public UUID summonerId() {
        return summonerId;
    }

    /**
     * Whether the storm may eat, corrupt, or blow up {@code block}. Tile entities, unbreakable blocks
     * and blocks in {@code protection.protected-worlds} are always refused. For a player-summoned
     * storm a synthetic {@link org.bukkit.event.block.BlockBreakEvent} is fired as the summoner and a
     * cancellation (claim, region, spawn protection) is honoured; while the summoner is offline the
     * storm cannot be attributed, so it leaves terrain alone. Unattributed storms (console or command
     * block, i.e. an admin) skip the event.
     */
    public boolean mayAlter(org.bukkit.block.Block block) {
        if (BlockGuard.isStructurallyProtected(block, config.protectedWorlds())) {
            return false;
        }
        if (summonerId == null) {
            return true;
        }
        Player summoner = plugin.getServer().getPlayer(summonerId);
        return summoner != null && BlockGuard.actorMayBreak(block, summoner);
    }

    /** True once the storm has gone too long without a valid target; the manager despawns it. */
    public boolean shouldDespawn() {
        return shouldDespawn;
    }

    // --- Mutators (behaviors drive growth/health) ----------------------------------------------

    /** Adds to the growth progress (from time, blocks eaten, mobs killed); never goes negative. */
    public void addProgress(double amount) {
        progress = Math.max(0.0, progress + amount);
    }

    /** Applies damage, but only when the core is exposed ({@link #coreExposed()}); otherwise ignored. */
    public void damage(double amount) {
        if (!coreExposed()) {
            return;
        }
        health -= amount;
    }

    public void setTarget(Player target) {
        this.target = target;
    }

    /** Moves the storm's center to {@code newCenter} (stored as a clone). */
    public void moveCenter(Location newCenter) {
        this.center = newCenter.clone();
    }

    // --- Lifecycle ------------------------------------------------------------------------------

    /** True once the storm's health has been depleted (only possible after the core is exposed). */
    public boolean dead() {
        return health <= 0.0;
    }

    /**
     * The death sequence for a storm whose health has been depleted, called by the manager when
     * {@link #dead()} becomes true (a despawn without death instead uses {@link #onRemove()} plus the
     * manager's own rig/boss-bar/restore cleanup). Plays a death sound and particle burst at the
     * storm's center (each gated by the matching ambience flag), drops the configured {@link
     * TwisterConfig#loot()} as items at the center, optionally reverts the world via {@link
     * WorldSnapshot#restore()} when {@link TwisterConfig#restoreOnDeath()} is set, then tears down the
     * boss bar, the visible {@link StormRig}, and finally {@link #onRemove()} (which releases the
     * forced chunk and removes the core hitbox through the behavior fan-out). Idempotent: the first
     * call runs the sequence and later calls are no-ops.
     */
    public void die() {
        if (died) {
            return;
        }
        died = true;

        World world = world();
        if (config.ambienceRoar()) {
            world.playSound(center, Sound.ENTITY_WITHER_DEATH, 4.0f, 0.8f);
        }
        if (config.ambienceCloudParticles()) {
            world.spawnParticle(Particle.EXPLOSION_EMITTER, center, 1);
        }

        for (TwisterConfig.LootEntry entry : config.loot()) {
            world.dropItemNaturally(center, new ItemStack(entry.material(), entry.amount()));
        }

        if (config.restoreOnDeath()) {
            snapshot.restore();
        }

        bossBar.removeAll();
        rig.remove();
        onRemove();
    }

    /**
     * The single cleanup entry point for a storm, called by the manager on death or despawn. Releases
     * the force-loaded chunk this storm was holding (see {@link #forceLoadCurrentChunk()}) so it does
     * not leak past removal, then fans out to every behavior's {@link StormBehavior#onRemove(WitherStorm)}
     * so they can drop their own resources. Idempotent: safe to call more than once.
     */
    public void onRemove() {
        if (forcedChunk != null) {
            forcedChunk.setForceLoaded(false);
            forcedChunk = null;
        }
        for (StormBehavior behavior : behaviors) {
            behavior.onRemove(this);
        }
    }

    /**
     * Advances the storm by one tick: accrues growth, retargets, drifts toward the target, recomputes
     * its phase, ticks every behavior, fires wither skulls on the configured interval, updates the
     * rig, and refreshes the boss bar and its viewers. Never removes itself; the manager reads
     * {@link #dead()} / {@link #shouldDespawn()} and handles removal.
     */
    public void tick(long tick) {
        if (center.getWorld() == null) {
            // The storm's world was unloaded out from under it; flag for despawn and bail before any
            // world access NPEs. The manager reaps flagged storms after the tick pass.
            shouldDespawn = true;
            return;
        }
        ticksAlive++;
        addProgress(config.timeProgressPerSecond() / 20.0);

        retarget();
        moveTowardTarget();

        Phase previous = phase;
        phase = GrowthModel.phaseFor(progress, p2, p3);
        if (phase.level() > previous.level() && phase == Phase.DESTROYER) {
            playExposureAmbience();
        }

        for (StormBehavior behavior : behaviors) {
            behavior.tick(this, tick);
        }

        fireSkull();
        rig.update(center, phase, GrowthModel.growthFraction(progress, phase, p2, p3), tick);
        updateBossBar();
    }

    // --- Internals ------------------------------------------------------------------------------

    private void retarget() {
        if (ticksAlive <= graceTicks) {
            // Spawn grace: the storm forms in place and hunts no one yet, so the summoner is not
            // instantly chased, pulled, or shot. Don't accrue the no-target despawn timer here.
            target = null;
            ticksWithoutTarget = 0;
            return;
        }
        if (isValidTarget(target)) {
            ticksWithoutTarget = 0;
            return;
        }
        Player nearest = nearestPlayerInRange();
        if (nearest != null) {
            target = nearest;
            ticksWithoutTarget = 0;
            return;
        }
        target = null;
        ticksWithoutTarget++;
        if (ticksWithoutTarget >= config.despawnAfterSeconds() * 20L) {
            shouldDespawn = true;
        }
    }

    private boolean isValidTarget(Player player) {
        if (player == null || !player.isOnline() || player.isDead()
                || player.getGameMode() == org.bukkit.GameMode.SPECTATOR) {
            return false;
        }
        if (!player.getWorld().equals(world())) {
            return false;
        }
        return player.getLocation().distanceSquared(center) <= leashRangeSquared();
    }

    private Player nearestPlayerInRange() {
        Player best = null;
        double bestSq = leashRangeSquared();
        for (Player player : world().getPlayers()) {
            if (player.isDead() || player.getGameMode() == org.bukkit.GameMode.SPECTATOR) {
                continue;
            }
            double sq = player.getLocation().distanceSquared(center);
            if (sq <= bestSq) {
                bestSq = sq;
                best = player;
            }
        }
        return best;
    }

    private double leashRangeSquared() {
        double range = config.leashRange();
        return range * range;
    }

    private void moveTowardTarget() {
        if (target == null) {
            forceLoadCurrentChunk();
            return;
        }
        double speed = config.phaseSpeed(phase.level());
        Location goal = target.getEyeLocation();
        Vector delta = goal.toVector().subtract(center.toVector());

        Vector horizontal = new Vector(delta.getX(), 0.0, delta.getZ());
        if (horizontal.lengthSquared() > 1.0e-6) {
            Vector step = horizontal.normalize().multiply(speed);
            center.add(step.getX(), 0.0, step.getZ());
        }

        double dy = goal.getY() - center.getY();
        double vy = Math.max(-VERTICAL_EASE, Math.min(VERTICAL_EASE, dy * 0.1));
        center.add(0.0, vy, 0.0);

        Vector toTarget = goal.toVector().subtract(center.toVector());
        if (toTarget.lengthSquared() > 1.0e-6) {
            center.setDirection(toTarget);
        }

        forceLoadCurrentChunk();
    }

    private void forceLoadCurrentChunk() {
        if (!config.forceLoadChunks()) {
            return;
        }
        Chunk current = center.getChunk();
        if (forcedChunk != null && (forcedChunk.getX() != current.getX()
                || forcedChunk.getZ() != current.getZ()
                || !forcedChunk.getWorld().equals(current.getWorld()))) {
            forcedChunk.setForceLoaded(false);
        }
        current.setForceLoaded(true);
        forcedChunk = current;
    }

    private void playExposureAmbience() {
        World world = world();
        if (config.ambienceRoar()) {
            world.playSound(center, Sound.ENTITY_WITHER_SPAWN, 4.0f, 0.6f);
        }
        if (config.ambienceLightning()) {
            world.strikeLightningEffect(center);
        }
    }

    private void fireSkull() {
        // skullIntervalTicks() is clamped >= 1 by TwisterConfig validation, so this modulo is safe.
        if (target == null || ticksAlive % config.skullIntervalTicks() != 0L) {
            return;
        }
        Location spawnAt = center.clone().add(0.0, 1.0, 0.0);
        Vector direction = target.getEyeLocation().toVector().subtract(spawnAt.toVector());
        if (direction.lengthSquared() < 1.0e-6) {
            return;
        }
        direction.normalize();
        WitherSkull skull = world().spawn(spawnAt, WitherSkull.class);
        skull.setDirection(direction);
        skull.setVelocity(direction.clone().multiply(1.2));
        skull.setYield(config.skullPower());
        skull.setIsIncendiary(config.skullIncendiary());
        // Tag the skull with its owning storm so the explosion crater can be snapshot-captured.
        skull.getPersistentDataContainer()
                .set(keys.stormId, org.bukkit.persistence.PersistentDataType.STRING, id().toString());
    }

    private void updateBossBar() {
        bossBar.setProgress(
                GrowthModel.bossBarProgress(phase, progress, p2, p3, health, maxHealth));
        bossBar.setTitle(title());
        manageViewers();
    }

    private String title() {
        return switch (phase) {
            case SUPER_WITHER -> "Wither Storm";
            case STORM -> "The Storm";
            case DESTROYER -> "The Destroyer";
        };
    }

    private void manageViewers() {
        double rangeSq = BOSS_BAR_RANGE * BOSS_BAR_RANGE;
        for (Player player : new ArrayList<>(bossBar.getPlayers())) {
            if (!player.getWorld().equals(world())
                    || player.getLocation().distanceSquared(center) > rangeSq) {
                bossBar.removePlayer(player);
            }
        }
        for (Player player : world().getPlayers()) {
            if (player.getLocation().distanceSquared(center) <= rangeSq
                    && !bossBar.getPlayers().contains(player)) {
                bossBar.addPlayer(player);
            }
        }
    }
}
