/*
 * TuesdayTwister - the protection gate every destructive storm write passes through.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.world;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;

/**
 * Decides whether the storm may eat, corrupt, or blow up a block.
 *
 * <ul>
 *   <li><b>Structural</b> ({@link #isStructurallyProtected}): never a tile entity (chests, furnaces,
 *       hoppers, signs, spawners... — their inventories/NBT cannot be snapshotted or restored), never
 *       an unbreakable block (bedrock, barriers, portal frames, command blocks...), never a block in
 *       a configured protected world.
 *   <li><b>Attribution</b> ({@link #actorMayBreak}): for a player-summoned storm, a synthetic
 *       cancellable {@link BlockBreakEvent} is fired as the summoner, so claim/region plugins can veto
 *       the change exactly as they would a hand-broken block.
 * </ul>
 *
 * <p>The unbreakable list is pure and unit-tested; the rest is Bukkit glue.
 */
public final class BlockGuard {

    /** Blocks no survival player can break; the storm never touches them either. */
    static final Set<Material> UNBREAKABLE = EnumSet.of(
            Material.BEDROCK,
            Material.BARRIER,
            Material.LIGHT,
            Material.STRUCTURE_VOID,
            Material.STRUCTURE_BLOCK,
            Material.JIGSAW,
            Material.COMMAND_BLOCK,
            Material.CHAIN_COMMAND_BLOCK,
            Material.REPEATING_COMMAND_BLOCK,
            Material.END_PORTAL,
            Material.END_PORTAL_FRAME,
            Material.END_GATEWAY,
            Material.NETHER_PORTAL,
            Material.REINFORCED_DEEPSLATE,
            Material.MOVING_PISTON,
            Material.TEST_BLOCK,
            Material.TEST_INSTANCE_BLOCK);

    private BlockGuard() {
    }

    /** Whether {@code type} is on the fixed unbreakable list (pure; no server needed). */
    public static boolean isUnbreakable(Material type) {
        return type != null && UNBREAKABLE.contains(type);
    }

    /**
     * Whether a block must never be modified regardless of who caused the change: it sits in a
     * protected world, is unbreakable (fixed list or negative hardness), or is a tile entity.
     */
    public static boolean isStructurallyProtected(Block block, Collection<String> protectedWorlds) {
        if (!protectedWorlds.isEmpty() && protectedWorlds.contains(block.getWorld().getName())) {
            return true;
        }
        Material type = block.getType();
        if (isUnbreakable(type) || type.getHardness() < 0.0f) {
            return true;
        }
        // getState(false) avoids copying a snapshot of the block entity just to test its type.
        return block.getState(false) instanceof TileState;
    }

    /**
     * Fires a synthetic {@link BlockBreakEvent} for {@code block} as {@code actor} and reports whether
     * it survived (no plugin cancelled it). Drops and XP are zeroed: the storm consumes the block.
     */
    public static boolean actorMayBreak(Block block, Player actor) {
        BlockBreakEvent event = new BlockBreakEvent(block, actor);
        event.setDropItems(false);
        event.setExpToDrop(0);
        actor.getServer().getPluginManager().callEvent(event);
        return !event.isCancelled();
    }
}
