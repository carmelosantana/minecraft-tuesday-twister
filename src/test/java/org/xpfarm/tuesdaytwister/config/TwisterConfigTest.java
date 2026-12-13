/*
 * TuesdayTwister - unit tests for the validated configuration loader.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Exercises {@link TwisterConfig} against headless {@link YamlConfiguration} instances, so no live
 * Bukkit server is required. Validation (clamp + warn) and material parsing are covered here.
 */
final class TwisterConfigTest {

    /** The negative-path fixtures deliberately trigger clamp/skip warnings; keep them out of test output. */
    @BeforeAll
    static void silenceValidationWarnings() {
        Logger.getLogger(TwisterConfig.class.getName()).setLevel(Level.OFF);
    }

    private static Path shippedConfig() {
        Path filtered = Path.of("target", "classes", "config.yml");
        return Files.exists(filtered) ? filtered : Path.of("src", "main", "resources", "config.yml");
    }

    private static TwisterConfig from(String yaml) {
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(new StringReader(yaml));
        return new TwisterConfig(cfg);
    }

    @Test
    void defaultsLoad() throws IOException {
        try (Reader reader = Files.newBufferedReader(shippedConfig())) {
            FileConfiguration cfg = YamlConfiguration.loadConfiguration(reader);
            TwisterConfig config = new TwisterConfig(cfg);

            assertEquals(1, config.maxActiveStorms());
            assertEquals(400.0, config.health());
            assertEquals(45.0, config.phase2Threshold());
            assertEquals(20, config.consumptionIntervalTicks());
            assertEquals(6, config.maxBlocksPerCycle());
            assertEquals(5, config.spawnGraceSeconds());
            assertEquals(24, config.beamRadius());
            assertTrue(config.protectedBlocks().contains(Material.BEDROCK));
            assertEquals(Material.COBBLED_DEEPSLATE, config.corruptionPalette().get(0));
            assertEquals(java.util.List.of(new TwisterConfig.LootEntry(Material.NETHER_STAR, 1)), config.loot());
            assertEquals(10.0, config.coreDamagePerHit());
            assertEquals(256, config.restoreBlocksPerTick());
            assertTrue(config.protectedWorlds().isEmpty());
        }
    }

    @Test
    void protectionAndRestoreKeysParse() {
        TwisterConfig config = from("protection:\n  protected-worlds: [spawn]\n"
                + "world-restore:\n  blocks-per-tick: 0\n");
        assertTrue(config.protectedWorlds().contains("spawn"));
        assertEquals(1, config.restoreBlocksPerTick());
    }

    @Test
    void phase3BelowPhase2IsClamped() {
        TwisterConfig config = from("growth:\n  phase2-threshold: 60\n  phase3-threshold: 10\n");
        assertEquals(60.0, config.phase3Threshold());
    }

    @Test
    void unknownProtectedBlockIsSkipped() {
        TwisterConfig config = from("consumption:\n  protected-blocks: [BEDROCK, NOT_A_BLOCK]\n");
        assertTrue(config.protectedBlocks().contains(Material.BEDROCK));
        assertEquals(1, config.protectedBlocks().size());
    }

    @Test
    void emptyPaletteFallsBackToObsidian() {
        TwisterConfig config = from("corruption:\n  palette: []\n");
        assertEquals(java.util.List.of(Material.OBSIDIAN), config.corruptionPalette());
    }

    @Test
    void maxActiveStormsFloorIsOne() {
        TwisterConfig config = from("max-active-storms: 0\n");
        assertEquals(1, config.maxActiveStorms());
    }

    @Test
    void phaseFromLevelAndNext() {
        assertEquals(Phase.STORM, Phase.fromLevel(2));
        assertEquals(1, Phase.STORM.beamCount());
        assertEquals(Phase.DESTROYER, Phase.DESTROYER.next());
        assertEquals(Phase.STORM, Phase.SUPER_WITHER.next());
    }
}
