/*
 * TuesdayTwister - the craftable "Command Block Book" that summons a Wither Storm when used.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.item;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.xpfarm.tuesdaytwister.Keys;

/**
 * The "Command Block Book": a plain named {@link Material#BOOK} tagged in its persistent-data
 * container with {@link Keys#summonItem}. Right-clicking it spawns a storm (see the listener); it is
 * also craftable when the recipe is enabled.
 *
 * <p>Deliberately Bedrock-safe: it is a stock item with an Adventure display name and lore and a PDC
 * byte flag — no custom model data, no client-side resource pack, nothing that assumes a Java client.
 * A plain {@link Material#BOOK} is used rather than a written book so right-clicking it fires a normal
 * {@code PlayerInteractEvent} (the summon trigger) instead of opening the Bedrock book-reader UI.
 * Both Java and Bedrock (via Geyser) players see a named book and can craft and use it.
 */
public final class SummonItem {

    private final Plugin plugin;
    private final Keys keys;

    public SummonItem(Plugin plugin, Keys keys) {
        this.plugin = plugin;
        this.keys = keys;
    }

    /** A fresh summon item: a named, lore-tagged written book carrying the {@link Keys#summonItem} flag. */
    public ItemStack create() {
        ItemStack item = new ItemStack(Material.BOOK);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Command Block Book", NamedTextColor.LIGHT_PURPLE)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.text("Right-click to summon a Wither Storm.", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false),
                Component.text("The end begins on Tuesday.", NamedTextColor.DARK_PURPLE)
                        .decoration(TextDecoration.ITALIC, true)));
        meta.getPersistentDataContainer().set(keys.summonItem, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    /** True when {@code stack} carries the {@link Keys#summonItem} flag (regardless of stack size). */
    public boolean isSummonItem(ItemStack stack) {
        if (stack == null || stack.getType() == Material.AIR || !stack.hasItemMeta()) {
            return false;
        }
        Byte flag = stack.getItemMeta().getPersistentDataContainer()
                .get(keys.summonItem, PersistentDataType.BYTE);
        return flag != null && flag == (byte) 1;
    }

    /**
     * (Re-)registers the shaped crafting recipe for the summon item, keyed by {@link Keys#summonItem}.
     * Any previously registered recipe with that key is removed first, so calling this again on a
     * config reload never throws an "already exists" error. The caller gates this on {@link
     * org.xpfarm.tuesdaytwister.config.TwisterConfig#recipeEnabled()}.
     *
     * <p>Recipe (echoing the canon — a command block bound into a book, wreathed in wither death):
     * a written-book-material {@link Material#BOOK} at the centre, soul sand in the corners, and
     * wither skeleton skulls on the edges.
     */
    public void registerRecipe() {
        NamespacedKey key = keys.summonItem;
        plugin.getServer().removeRecipe(key);

        ShapedRecipe recipe = new ShapedRecipe(key, create());
        recipe.shape("SKS", "KBK", "SKS");
        recipe.setIngredient('B', Material.BOOK);
        recipe.setIngredient('K', new RecipeChoice.MaterialChoice(Material.WITHER_SKELETON_SKULL));
        recipe.setIngredient('S', Material.SOUL_SAND);
        plugin.getServer().addRecipe(recipe);
    }
}
