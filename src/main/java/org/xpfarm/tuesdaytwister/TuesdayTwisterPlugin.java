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

import org.bukkit.plugin.java.JavaPlugin;

/**
 * Plugin bootstrap.
 *
 * <p>Scaffold stub: this establishes a buildable, loadable plugin so CI is green from the first
 * push. The Wither Storm engine (summoning, the display-entity rig, growth, tractor beams,
 * corruption, world snapshot/restore, and the command-block core) is implemented at gate 4 by
 * {@code minecraft-plugin-dev}, per {@code docs/superpowers/specs/2026-08-19-tuesday-twister-design.md}.
 */
public final class TuesdayTwisterPlugin extends JavaPlugin {

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getLogger().info("TuesdayTwister enabled (scaffold stub; engine implemented at gate 4).");
    }

    @Override
    public void onDisable() {
        getLogger().info("TuesdayTwister disabled.");
    }
}
