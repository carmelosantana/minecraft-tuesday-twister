/*
 * TuesdayTwister - summons an on-brand, growing Wither Storm raid boss.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import org.xpfarm.tuesdaytwister.command.TwisterCommand;
import org.xpfarm.tuesdaytwister.config.TwisterConfig;
import org.xpfarm.tuesdaytwister.item.SummonItem;
import org.xpfarm.tuesdaytwister.listener.StormListener;
import org.xpfarm.tuesdaytwister.storm.StormManager;

/**
 * Plugin bootstrap: builds the {@link Keys}, {@link TwisterConfig}, and {@link StormManager}, cleans
 * up orphaned rigs/snapshots from a previous run, starts the global storm tick, and wires the
 * {@code /twister} command, the {@link StormListener}, and the craftable summon recipe.
 */
public final class TuesdayTwisterPlugin extends JavaPlugin {

    private Keys keys;
    private TwisterConfig config;
    private StormManager manager;
    private SummonItem summonItem;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        keys = new Keys(this);
        config = new TwisterConfig(this);
        manager = new StormManager(this, keys, config);
        summonItem = new SummonItem(this, keys);

        manager.cleanupOrphans();
        manager.start();

        PluginCommand command = getCommand("twister");
        if (command != null) {
            TwisterCommand executor = new TwisterCommand(this, manager, config, summonItem);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        } else {
            getLogger().severe("Command 'twister' is missing from plugin.yml; it will not respond.");
        }

        getServer().getPluginManager()
                .registerEvents(new StormListener(manager, config, keys, summonItem), this);

        applyRecipe();

        getLogger().info("TuesdayTwister enabled.");
    }

    @Override
    public void onDisable() {
        if (manager != null) {
            manager.shutdown();
        }
        getLogger().info("TuesdayTwister disabled.");
    }

    /**
     * Re-reads {@code config.yml} and re-applies the derived state that depends on it (currently the
     * summon recipe). Invoked by {@code /twister reload}.
     */
    public void reload() {
        reloadConfig();
        config.reload(this);
        applyRecipe();
    }

    /**
     * Registers the summon-item recipe when both the item and the recipe are enabled, and removes any
     * stale registration otherwise. {@link SummonItem#registerRecipe()} first clears any existing
     * recipe under the same key, so this is safe to call repeatedly across reloads.
     */
    private void applyRecipe() {
        if (config.summonItemEnabled() && config.recipeEnabled()) {
            summonItem.registerRecipe();
        } else {
            getServer().removeRecipe(keys.summonItem);
        }
    }
}
