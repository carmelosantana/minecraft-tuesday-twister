/*
 * TuesdayTwister - namespaced keys used to tag the storm's entities and items.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

/**
 * The {@link NamespacedKey}s the plugin stamps onto persistent-data containers, so a display-entity
 * rig, its command-block core, and the summon item can be recognised across server restarts.
 */
public final class Keys {

    /** Marks the interaction/display entities that make up the storm rig. */
    public final NamespacedKey rig;

    /** Marks the command-block core entity (the phase-3 weak point). */
    public final NamespacedKey core;

    /** Stores the storm's identifier so a rig can be re-associated with its storm. */
    public final NamespacedKey stormId;

    /** Marks the item that summons a storm when used. */
    public final NamespacedKey summonItem;

    public Keys(Plugin plugin) {
        this.rig = new NamespacedKey(plugin, "rig");
        this.core = new NamespacedKey(plugin, "core");
        this.stormId = new NamespacedKey(plugin, "storm_id");
        this.summonItem = new NamespacedKey(plugin, "summon_item");
    }
}
