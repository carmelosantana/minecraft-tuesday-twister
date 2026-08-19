/*
 * TuesdayTwister - the visible display-entity rig that is the Wither Storm's body.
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
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.xpfarm.tuesdaytwister.Keys;
import org.xpfarm.tuesdaytwister.config.Phase;

/**
 * Builds and animates the Wither Storm's visible body out of {@link BlockDisplay} entities: a dark
 * central core, three purple-eyed heads arranged around it, and (from phase 2) writhing tentacle
 * chains hanging beneath. Vanilla clients see only ordinary display entities, so the whole "mob" is
 * assembled here rather than as a real entity.
 *
 * <p>The pure sway/droop geometry of the tentacles lives in {@link Tentacles}; this class is the
 * Bukkit glue that spawns, transforms, and interpolates the displays. It is exercised at runtime
 * (gate 7a) rather than by unit tests.
 */
public final class StormRig {

    /** How the head displays are placed on the horizontal ring around the core, in radians. */
    private static final double[] HEAD_ANGLES = {0.0, 2.0 * Math.PI / 3.0, 4.0 * Math.PI / 3.0};

    /** Horizontal radius (blocks, before scaling) at which the heads orbit the core. */
    private static final double HEAD_RADIUS = 1.5;

    /** Height (blocks, before scaling) the heads sit above the core. */
    private static final double HEAD_HEIGHT = 1.0;

    /** Segments per tentacle chain. Kept small so the total display count stays modest. */
    private static final int SEGMENTS_PER_TENTACLE = 4;

    /** How far (blocks, before scaling) a tentacle chain reaches below its anchor. */
    private static final double TENTACLE_REACH = 6.0;

    /** Horizontal radius (blocks, before scaling) at which tentacle chains anchor around the core. */
    private static final double TENTACLE_RADIUS = 1.0;

    private final Plugin plugin;
    private final Keys keys;
    private final UUID stormId;

    private BlockDisplay core;
    private final List<BlockDisplay> heads = new ArrayList<>();
    private final List<BlockDisplay> eyes = new ArrayList<>();

    /** Each inner list is one tentacle chain of {@link #SEGMENTS_PER_TENTACLE} segment displays. */
    private final List<List<BlockDisplay>> tentacles = new ArrayList<>();

    public StormRig(Plugin plugin, Keys keys, UUID stormId) {
        this.plugin = plugin;
        this.keys = keys;
        this.stormId = stormId;
    }

    /** The per-phase base scale the whole rig is drawn at before intra-phase growth is applied. */
    private static float baseScale(Phase phase) {
        return switch (phase) {
            case SUPER_WITHER -> 1.0f;
            case STORM -> 2.0f;
            case DESTROYER -> 3.5f;
        };
    }

    /** How many tentacle chains a phase shows. */
    private static int tentacleCount(Phase phase) {
        if (!phase.tentacles()) {
            return 0;
        }
        return phase == Phase.DESTROYER ? 6 : 3;
    }

    /**
     * Spawns the rig at {@code center} for the given phase: the core, three heads with eyes, and the
     * phase's tentacle chains. Every entity is tagged with the storm's id in its PDC.
     */
    public void spawn(Location center, Phase phase) {
        World world = center.getWorld();
        float scale = baseScale(phase);

        core = spawnDisplay(world, center, Material.CRYING_OBSIDIAN, new Vector3f(), scale);

        for (double angle : HEAD_ANGLES) {
            Vector3f offset = headOffset(angle, scale);
            BlockDisplay head = spawnDisplay(world, center, Material.OBSIDIAN, offset, scale);
            heads.add(head);

            Vector3f eyeOffset = new Vector3f(offset).add((float) (Math.sin(angle) * 0.1 * scale),
                    0.2f * scale, (float) (Math.cos(angle) * 0.1 * scale));
            BlockDisplay eye = spawnDisplay(world, center, Material.PURPLE_STAINED_GLASS, eyeOffset,
                    scale * 0.3f);
            eye.setBrightness(new Display.Brightness(15, 15));
            eyes.add(eye);
        }

        for (int i = 0; i < tentacleCount(phase); i++) {
            tentacles.add(spawnTentacle(world, center, i, tentacleCount(phase), scale, 0L));
        }
    }

    /**
     * Repositions and rescales the whole rig relative to {@code center} for the current phase,
     * applying intra-phase growth and animating the tentacles. If the phase gained or lost tentacle
     * chains since the last update, they are added or removed here.
     *
     * <p>Because a {@code Transformation}'s translation is relative to each entity's own location,
     * every display is first teleported to {@code center} and then given its per-part local offset.
     * The rig was originally spawned at {@code center}, so teleporting the whole set to the current
     * {@code center} each tick keeps the body assembled while it follows the roaming storm. Part
     * offsets scale with the rig so heads/tentacles orbit proportionally as the storm grows.
     */
    public void update(Location center, Phase phase, double growthFraction, long tick) {
        if (core == null) {
            return;
        }
        World world = center.getWorld();
        float scale = (float) (baseScale(phase) * (1.0 + growthFraction));

        applyTransform(core, center, new Vector3f(), scale);

        for (int i = 0; i < heads.size(); i++) {
            applyTransform(heads.get(i), center, headOffset(HEAD_ANGLES[i], scale), scale);
        }
        for (int i = 0; i < eyes.size(); i++) {
            double angle = HEAD_ANGLES[i];
            Vector3f eyeOffset = headOffset(angle, scale).add((float) (Math.sin(angle) * 0.1 * scale),
                    0.2f * scale, (float) (Math.cos(angle) * 0.1 * scale));
            applyTransform(eyes.get(i), center, eyeOffset, scale * 0.3f);
        }

        int want = tentacleCount(phase);
        while (tentacles.size() < want) {
            tentacles.add(spawnTentacle(world, center, tentacles.size(), want, scale, tick));
        }
        while (tentacles.size() > want) {
            removeAll(tentacles.remove(tentacles.size() - 1));
        }

        for (int t = 0; t < tentacles.size(); t++) {
            List<BlockDisplay> chain = tentacles.get(t);
            Vector3f anchor = tentacleAnchor(t, tentacles.size(), scale);
            for (int s = 0; s < chain.size(); s++) {
                Vector3f seg = new Vector3f(anchor).add(
                        Tentacles.segmentOffset(s, chain.size(), tick, TENTACLE_REACH).mul(scale));
                applyTransform(chain.get(s), center, seg, scale * 0.6f);
            }
        }
    }

    /** Removes every entity that makes up this rig. */
    public void remove() {
        if (core != null) {
            core.remove();
            core = null;
        }
        removeAll(heads);
        removeAll(eyes);
        for (List<BlockDisplay> chain : tentacles) {
            removeAll(chain);
        }
        tentacles.clear();
    }

    /** The UUIDs of every live entity in this rig, for persistence/lookup. */
    public List<UUID> entityIds() {
        List<UUID> ids = new ArrayList<>();
        if (core != null) {
            ids.add(core.getUniqueId());
        }
        for (BlockDisplay head : heads) {
            ids.add(head.getUniqueId());
        }
        for (BlockDisplay eye : eyes) {
            ids.add(eye.getUniqueId());
        }
        for (List<BlockDisplay> chain : tentacles) {
            for (BlockDisplay seg : chain) {
                ids.add(seg.getUniqueId());
            }
        }
        return ids;
    }

    private List<BlockDisplay> spawnTentacle(World world, Location center, int index, int count,
            float scale, long tick) {
        List<BlockDisplay> chain = new ArrayList<>(SEGMENTS_PER_TENTACLE);
        Vector3f anchor = tentacleAnchor(index, count, scale);
        for (int s = 0; s < SEGMENTS_PER_TENTACLE; s++) {
            Vector3f seg = new Vector3f(anchor).add(
                    Tentacles.segmentOffset(s, SEGMENTS_PER_TENTACLE, tick, TENTACLE_REACH).mul(scale));
            chain.add(spawnDisplay(world, center, Material.OBSIDIAN, seg, scale * 0.6f));
        }
        return chain;
    }

    private Vector3f headOffset(double angle, float scale) {
        return new Vector3f((float) (Math.cos(angle) * HEAD_RADIUS * scale),
                (float) (HEAD_HEIGHT * scale), (float) (Math.sin(angle) * HEAD_RADIUS * scale));
    }

    private Vector3f tentacleAnchor(int index, int count, float scale) {
        double angle = count == 0 ? 0.0 : (2.0 * Math.PI * index / count);
        return new Vector3f((float) (Math.cos(angle) * TENTACLE_RADIUS * scale), 0.0f,
                (float) (Math.sin(angle) * TENTACLE_RADIUS * scale));
    }

    private BlockDisplay spawnDisplay(World world, Location center, Material material,
            Vector3f offset, float scale) {
        BlockDisplay display = world.spawn(center, BlockDisplay.class, d -> {
            d.setBlock(material.createBlockData());
            d.getPersistentDataContainer().set(keys.rig, PersistentDataType.STRING,
                    stormId.toString());
        });
        display.setTransformation(new Transformation(offset, new Quaternionf(),
                new Vector3f(scale, scale, scale), new Quaternionf()));
        return display;
    }

    private void applyTransform(BlockDisplay display, Location center, Vector3f offset, float scale) {
        display.teleport(center);
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(2);
        display.setTransformation(new Transformation(offset, new Quaternionf(),
                new Vector3f(scale, scale, scale), new Quaternionf()));
    }

    private static void removeAll(List<BlockDisplay> displays) {
        for (BlockDisplay display : displays) {
            display.remove();
        }
        displays.clear();
    }
}
