/*
 * TuesdayTwister - the validated, hot-reloadable view over config.yml.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.config;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * A validated snapshot of {@code config.yml}. Every value is read and sanitised once at construction
 * (or {@link #reload(JavaPlugin)}); out-of-range values are clamped and logged as warnings rather
 * than thrown, so a typo in the config never stops the storm from running. Accessors return the
 * already-validated values.
 */
public final class TwisterConfig {

    /** A single core-drop loot entry. */
    public record LootEntry(Material material, int amount) {}

    private static final double[] DEFAULT_PHASE_SPEED = {0.10, 0.15, 0.28};

    private int maxActiveStorms;
    private double health;

    private double timeProgressPerSecond;
    private double progressPerBlock;
    private double progressPerMob;
    private double phase2Threshold;
    private double phase3Threshold;

    private double spawnOffsetDistance;
    private double spawnOffsetHeight;
    private int spawnGraceSeconds;

    private double[] phaseSpeed;
    private int leashRange;
    private int despawnAfterSeconds;
    private boolean forceLoadChunks;

    private int beamRadius;
    private double beamPullStrength;
    private int witherDurationTicks;
    private int witherAmplifier;

    private int consumptionIntervalTicks;
    private int consumptionRadius;
    private int maxBlocksPerCycle;
    private Set<Material> protectedBlocks;

    private int corruptionRadius;
    private List<Material> corruptionPalette;

    private int skullIntervalTicks;
    private int skullPower;
    private boolean skullIncendiary;

    private boolean restoreOnDeath;
    private boolean restoreOnDespawn;
    private boolean persistSnapshots;
    private int restoreBlocksPerTick;

    private Set<String> protectedWorlds;

    private boolean ambienceRoar;
    private boolean ambienceLightning;
    private boolean ambienceCloudParticles;

    private List<LootEntry> loot;

    private boolean summonItemEnabled;
    private boolean recipeEnabled;

    private double coreHitboxWidth;
    private double coreHitboxHeight;
    private double coreDamagePerHit;

    public TwisterConfig(JavaPlugin plugin) {
        load(plugin.getConfig(), plugin.getLogger());
    }

    TwisterConfig(FileConfiguration cfg) {
        load(cfg, Logger.getLogger(TwisterConfig.class.getName()));
    }

    /** Re-reads and re-validates from the plugin's live config, so {@code /twister reload} needs no restart. */
    public void reload(JavaPlugin plugin) {
        load(plugin.getConfig(), plugin.getLogger());
    }

    private void load(FileConfiguration cfg, Logger log) {
        maxActiveStorms = atLeast((int) cfg.getLong("max-active-storms", 1), 1, "max-active-storms", log);
        health = above(cfg.getDouble("health", 400.0), 0.0, 400.0, "health", log);

        timeProgressPerSecond = cfg.getDouble("growth.time-progress-per-second", 1.0);
        progressPerBlock = cfg.getDouble("growth.progress-per-block", 0.25);
        progressPerMob = cfg.getDouble("growth.progress-per-mob", 1.0);
        phase2Threshold = atLeast(cfg.getDouble("growth.phase2-threshold", 45.0), 0.0, "growth.phase2-threshold", log);
        phase3Threshold = atLeast(cfg.getDouble("growth.phase3-threshold", 120.0), 0.0, "growth.phase3-threshold", log);
        if (phase3Threshold < phase2Threshold) {
            log.warning("growth.phase3-threshold (" + phase3Threshold + ") is below phase2-threshold ("
                    + phase2Threshold + "); clamping phase3 to phase2.");
            phase3Threshold = phase2Threshold;
        }

        spawnOffsetDistance = atLeast(cfg.getDouble("spawn.offset-distance", 20.0), 0.0, "spawn.offset-distance", log);
        spawnOffsetHeight = atLeast(cfg.getDouble("spawn.offset-height", 12.0), 0.0, "spawn.offset-height", log);
        spawnGraceSeconds = atLeast((int) cfg.getLong("spawn.grace-seconds", 5), 0, "spawn.grace-seconds", log);

        phaseSpeed = readPhaseSpeed(cfg, log);
        leashRange = atLeast((int) cfg.getLong("movement.leash-range", 256), 1, "movement.leash-range", log);
        despawnAfterSeconds =
                atLeast((int) cfg.getLong("movement.despawn-after-seconds", 600), 1, "movement.despawn-after-seconds", log);
        forceLoadChunks = cfg.getBoolean("movement.force-load-chunks", true);

        beamRadius = atLeast((int) cfg.getLong("tractor-beam.radius", 24), 1, "tractor-beam.radius", log);
        beamPullStrength = cfg.getDouble("tractor-beam.pull-strength", 0.35);
        witherDurationTicks = (int) cfg.getLong("tractor-beam.wither-duration-ticks", 100);
        witherAmplifier = (int) cfg.getLong("tractor-beam.wither-amplifier", 0);

        consumptionIntervalTicks =
                atLeast((int) cfg.getLong("consumption.interval-ticks", 20), 1, "consumption.interval-ticks", log);
        consumptionRadius = atLeast((int) cfg.getLong("consumption.radius", 6), 1, "consumption.radius", log);
        maxBlocksPerCycle =
                atLeast((int) cfg.getLong("consumption.max-blocks-per-cycle", 6), 0, "consumption.max-blocks-per-cycle", log);
        protectedBlocks = readMaterialSet(cfg, "consumption.protected-blocks", log);

        corruptionRadius = atLeast((int) cfg.getLong("corruption.radius", 10), 1, "corruption.radius", log);
        corruptionPalette = readPalette(cfg, log);

        skullIntervalTicks = atLeast((int) cfg.getLong("skulls.interval-ticks", 60), 1, "skulls.interval-ticks", log);
        skullPower = (int) cfg.getLong("skulls.power", 2);
        skullIncendiary = cfg.getBoolean("skulls.incendiary", true);

        restoreOnDeath = cfg.getBoolean("world-restore.on-death", true);
        restoreOnDespawn = cfg.getBoolean("world-restore.on-despawn", true);
        persistSnapshots = cfg.getBoolean("world-restore.persist-snapshots", true);
        restoreBlocksPerTick = atLeast((int) cfg.getLong("world-restore.blocks-per-tick", 256), 1,
                "world-restore.blocks-per-tick", log);

        protectedWorlds = Set.copyOf(cfg.getStringList("protection.protected-worlds"));

        ambienceRoar = cfg.getBoolean("ambience.roar", true);
        ambienceLightning = cfg.getBoolean("ambience.lightning", true);
        ambienceCloudParticles = cfg.getBoolean("ambience.cloud-particles", true);

        loot = readLoot(cfg, log);

        summonItemEnabled = cfg.getBoolean("summon-item.enabled", true);
        recipeEnabled = cfg.getBoolean("summon-item.recipe-enabled", true);

        coreHitboxWidth = above(cfg.getDouble("core.hitbox-width", 3.0), 0.0, 3.0, "core.hitbox-width", log);
        coreHitboxHeight = above(cfg.getDouble("core.hitbox-height", 3.0), 0.0, 3.0, "core.hitbox-height", log);
        coreDamagePerHit = above(cfg.getDouble("core.damage-per-hit", 10.0), 0.0, 10.0, "core.damage-per-hit", log);
    }

    private static int atLeast(int value, int min, String path, Logger log) {
        if (value < min) {
            log.warning(path + " (" + value + ") is below the minimum " + min + "; clamping.");
            return min;
        }
        return value;
    }

    private static double atLeast(double value, double min, String path, Logger log) {
        if (value < min) {
            log.warning(path + " (" + value + ") is below the minimum " + min + "; clamping.");
            return min;
        }
        return value;
    }

    private static double above(double value, double min, double fallback, String path, Logger log) {
        if (value <= min) {
            log.warning(path + " (" + value + ") must be greater than " + min + "; using " + fallback + ".");
            return fallback;
        }
        return value;
    }

    private static double[] readPhaseSpeed(FileConfiguration cfg, Logger log) {
        List<Double> list = cfg.getDoubleList("movement.phase-speed");
        if (list.size() < 3) {
            if (cfg.contains("movement.phase-speed")) {
                log.warning("movement.phase-speed must list 3 values; using defaults [0.10, 0.15, 0.28].");
            }
            return DEFAULT_PHASE_SPEED.clone();
        }
        return new double[] {list.get(0), list.get(1), list.get(2)};
    }

    private static Set<Material> readMaterialSet(FileConfiguration cfg, String path, Logger log) {
        Set<Material> result = new LinkedHashSet<>();
        for (String name : cfg.getStringList(path)) {
            Material material = Material.matchMaterial(name);
            if (material == null) {
                log.warning(path + ": unknown material '" + name + "'; skipping.");
                continue;
            }
            result.add(material);
        }
        return result;
    }

    private static List<Material> readPalette(FileConfiguration cfg, Logger log) {
        List<Material> palette = new ArrayList<>();
        for (String name : cfg.getStringList("corruption.palette")) {
            Material material = Material.matchMaterial(name);
            if (material == null) {
                log.warning("corruption.palette: unknown material '" + name + "'; skipping.");
                continue;
            }
            palette.add(material);
        }
        if (palette.isEmpty()) {
            log.warning("corruption.palette has no valid entries; falling back to [OBSIDIAN].");
            return List.of(Material.OBSIDIAN);
        }
        return palette;
    }

    private static List<LootEntry> readLoot(FileConfiguration cfg, Logger log) {
        List<LootEntry> entries = new ArrayList<>();
        for (String raw : cfg.getStringList("loot")) {
            String[] parts = raw.split(":", 2);
            Material material = Material.matchMaterial(parts[0].trim());
            if (material == null) {
                log.warning("loot: unknown material in entry '" + raw + "'; skipping.");
                continue;
            }
            int amount;
            try {
                amount = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : 1;
            } catch (NumberFormatException e) {
                log.warning("loot: bad amount in entry '" + raw + "'; skipping.");
                continue;
            }
            if (amount < 1) {
                log.warning("loot: amount below 1 in entry '" + raw + "'; skipping.");
                continue;
            }
            entries.add(new LootEntry(material, amount));
        }
        return entries;
    }

    public int maxActiveStorms() {
        return maxActiveStorms;
    }

    public double health() {
        return health;
    }

    public double timeProgressPerSecond() {
        return timeProgressPerSecond;
    }

    public double progressPerBlock() {
        return progressPerBlock;
    }

    public double progressPerMob() {
        return progressPerMob;
    }

    public double phase2Threshold() {
        return phase2Threshold;
    }

    public double phase3Threshold() {
        return phase3Threshold;
    }

    /** Blocks ahead of the summoner (in their facing direction) a player-summoned storm forms. */
    public double spawnOffsetDistance() {
        return spawnOffsetDistance;
    }

    /** Blocks above the summoner a player-summoned storm forms. */
    public double spawnOffsetHeight() {
        return spawnOffsetHeight;
    }

    /** Seconds after spawn during which the storm targets no one (no chase, pull, or skulls). */
    public int spawnGraceSeconds() {
        return spawnGraceSeconds;
    }

    /** Drift speed (blocks/tick) for the given phase level (1-3); the level is clamped to that range. */
    public double phaseSpeed(int level) {
        int index = Math.max(1, Math.min(3, level)) - 1;
        return phaseSpeed[index];
    }

    public int leashRange() {
        return leashRange;
    }

    public int despawnAfterSeconds() {
        return despawnAfterSeconds;
    }

    public boolean forceLoadChunks() {
        return forceLoadChunks;
    }

    public int beamRadius() {
        return beamRadius;
    }

    public double beamPullStrength() {
        return beamPullStrength;
    }

    public int witherDurationTicks() {
        return witherDurationTicks;
    }

    public int witherAmplifier() {
        return witherAmplifier;
    }

    public int consumptionIntervalTicks() {
        return consumptionIntervalTicks;
    }

    public int consumptionRadius() {
        return consumptionRadius;
    }

    public int maxBlocksPerCycle() {
        return maxBlocksPerCycle;
    }

    public Set<Material> protectedBlocks() {
        return protectedBlocks;
    }

    public int corruptionRadius() {
        return corruptionRadius;
    }

    public List<Material> corruptionPalette() {
        return corruptionPalette;
    }

    public int skullIntervalTicks() {
        return skullIntervalTicks;
    }

    public int skullPower() {
        return skullPower;
    }

    public boolean skullIncendiary() {
        return skullIncendiary;
    }

    public boolean restoreOnDeath() {
        return restoreOnDeath;
    }

    public boolean restoreOnDespawn() {
        return restoreOnDespawn;
    }

    public boolean persistSnapshots() {
        return persistSnapshots;
    }

    /** Upper bound on blocks restored per server tick; restore is spread across ticks. */
    public int restoreBlocksPerTick() {
        return restoreBlocksPerTick;
    }

    /** World names in which the storm never modifies terrain (it still fights and grows). */
    public Set<String> protectedWorlds() {
        return protectedWorlds;
    }

    public boolean ambienceRoar() {
        return ambienceRoar;
    }

    public boolean ambienceLightning() {
        return ambienceLightning;
    }

    public boolean ambienceCloudParticles() {
        return ambienceCloudParticles;
    }

    public List<LootEntry> loot() {
        return loot;
    }

    public boolean summonItemEnabled() {
        return summonItemEnabled;
    }

    public boolean recipeEnabled() {
        return recipeEnabled;
    }

    public double coreHitboxWidth() {
        return coreHitboxWidth;
    }

    public double coreHitboxHeight() {
        return coreHitboxHeight;
    }

    public double coreDamagePerHit() {
        return coreDamagePerHit;
    }
}
