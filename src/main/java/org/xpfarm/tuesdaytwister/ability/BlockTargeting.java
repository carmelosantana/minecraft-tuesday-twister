/*
 * TuesdayTwister - pure eligibility and palette math shared by the consumption and corruption abilities.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.ability;

import java.util.List;
import java.util.Set;
import org.bukkit.Material;

/**
 * Pure decision helpers shared by the storm's block-affecting abilities. Kept free of any Bukkit
 * world/entity state so the eligibility rule ({@link #isEdible}) and the corruption progression
 * ({@link #nextCorruption}) can be unit-tested directly.
 */
public final class BlockTargeting {

    private BlockTargeting() {
    }

    /**
     * Whether the storm may eat a block of {@code type}. Air (in any form), {@link Material#BEDROCK},
     * and anything listed in {@code protectedBlocks} are never edible; everything else is.
     */
    public static boolean isEdible(Material type, Set<Material> protectedBlocks) {
        if (type == null || isAir(type) || type == Material.BEDROCK) {
            return false;
        }
        return !protectedBlocks.contains(type);
    }

    /** Whether {@code type} is one of the three air materials. */
    private static boolean isAir(Material type) {
        return type == Material.AIR || type == Material.CAVE_AIR || type == Material.VOID_AIR;
    }

    /**
     * The next material in the corruption progression. If {@code current} is not part of the palette
     * the progression starts at the first palette entry; otherwise it advances one step, saturating
     * at the last entry so a fully corrupted block stays put.
     */
    public static Material nextCorruption(Material current, List<Material> palette) {
        int index = palette.indexOf(current);
        if (index < 0) {
            return palette.get(0);
        }
        int next = Math.min(index + 1, palette.size() - 1);
        return palette.get(next);
    }
}
