/*
 * TuesdayTwister - tests for the fixed unbreakable-block list.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.world;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class BlockGuardTest {

    @Test
    void unbreakableBlocksAreProtected() {
        for (Material m : new Material[] {Material.BEDROCK, Material.BARRIER, Material.END_PORTAL_FRAME,
                Material.COMMAND_BLOCK, Material.REPEATING_COMMAND_BLOCK, Material.CHAIN_COMMAND_BLOCK,
                Material.STRUCTURE_BLOCK, Material.JIGSAW, Material.END_GATEWAY, Material.REINFORCED_DEEPSLATE}) {
            assertTrue(BlockGuard.isUnbreakable(m), m.name());
        }
    }

    @Test
    void ordinaryBlocksAreNot() {
        assertFalse(BlockGuard.isUnbreakable(Material.STONE));
        assertFalse(BlockGuard.isUnbreakable(Material.GRASS_BLOCK));
        assertFalse(BlockGuard.isUnbreakable(null));
    }
}
