/*
 * TuesdayTwister - tests for the pure block-eligibility and corruption-palette helpers.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.ability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class BlockTargetingTest {

    @Test
    void airNotEdible() {
        assertFalse(BlockTargeting.isEdible(Material.AIR, Set.of()));
    }

    @Test
    void protectedNotEdible() {
        assertFalse(BlockTargeting.isEdible(Material.CHEST, Set.of(Material.CHEST)));
    }

    @Test
    void stoneEdible() {
        assertTrue(BlockTargeting.isEdible(Material.STONE, Set.of(Material.CHEST)));
    }

    @Test
    void bedrockNeverEdible() {
        assertFalse(BlockTargeting.isEdible(Material.BEDROCK, Set.of()));
    }

    @Test
    void nextCorruptionStartsAtFirst() {
        List<Material> palette = List.of(Material.NETHERRACK, Material.BLACKSTONE, Material.OBSIDIAN);
        assertEquals(Material.NETHERRACK, BlockTargeting.nextCorruption(Material.GRASS_BLOCK, palette));
    }

    @Test
    void nextCorruptionAdvances() {
        List<Material> palette = List.of(Material.NETHERRACK, Material.BLACKSTONE, Material.OBSIDIAN);
        assertEquals(Material.BLACKSTONE, BlockTargeting.nextCorruption(Material.NETHERRACK, palette));
        assertEquals(Material.OBSIDIAN, BlockTargeting.nextCorruption(Material.OBSIDIAN, palette));
    }
}
