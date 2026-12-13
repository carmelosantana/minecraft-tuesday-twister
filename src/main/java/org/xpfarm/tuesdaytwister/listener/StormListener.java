/*
 * TuesdayTwister - the event glue: summon-on-use, target cleanup, and core-hit routing.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.listener;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.xpfarm.tuesdaytwister.Keys;
import org.xpfarm.tuesdaytwister.config.TwisterConfig;
import org.xpfarm.tuesdaytwister.item.SummonItem;
import org.xpfarm.tuesdaytwister.storm.SpawnPlacement;
import org.xpfarm.tuesdaytwister.storm.StormManager;
import org.xpfarm.tuesdaytwister.storm.WitherStorm;

/**
 * Wires player actions to the storm engine:
 *
 * <ul>
 *   <li><b>Summon on use</b> — a main-hand right-click with a {@link SummonItem} (and the
 *       {@code tuesdaytwister.summon} permission) spawns a storm ahead of and above the player (via
 *       {@link SpawnPlacement}, so they are not consumed on the spot) and consumes one item.
 *   <li><b>Target cleanup</b> — when a player quits, any storm targeting them drops the target so it
 *       retargets on its next tick (the storm already ignores offline players, so this is a courtesy).
 *   <li><b>Core-hit routing</b> — a hit on the core {@link Interaction} routes {@link
 *       TwisterConfig#coreDamagePerHit()} into the owning storm's {@link WitherStorm#damage(double)}
 *       (which only lands while the core is exposed).
 * </ul>
 *
 * <p><b>Core-hit path.</b> Paper's {@link PrePlayerAttackEntityEvent} is the primary route and is the
 * one expected to fire when a player left-clicks the {@link Interaction} hitbox. Because Interaction
 * attack delivery has historically been version-sensitive, {@link EntityDamageByEntityEvent} is kept
 * as a fallback. Both funnel through {@link #routeCoreHit} with per-tick de-duplication so a single
 * swing is never counted twice. Gate 7a confirms which path fires and removes the dead one.
 *
 * <p>Bedrock-safe: the only player input is a right-click and a left-click attack, both of which
 * Geyser translates natively; there is no chat prompt, GUI, or Java-only interaction.
 */
public final class StormListener implements Listener {

    private final StormManager manager;
    private final TwisterConfig config;
    private final Keys keys;
    private final SummonItem summonItem;

    /** Identifies the last core hit already routed (storm id + server tick), for de-duplication. */
    private String lastRoutedKey;

    public StormListener(StormManager manager, TwisterConfig config, Keys keys, SummonItem summonItem) {
        this.manager = manager;
        this.config = config;
        this.keys = keys;
        this.summonItem = summonItem;
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return; // ignore the off-hand duplicate event
        }
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (!summonItem.isSummonItem(event.getItem())) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.hasPermission("tuesdaytwister.summon")) {
            return;
        }

        event.setCancelled(true);
        Location where = SpawnPlacement.forSummoner(player.getLocation(),
                config.spawnOffsetDistance(), config.spawnOffsetHeight());
        if (manager.spawn(where, player.getUniqueId()).isEmpty()) {
            return; // at the storm cap; the item is not consumed
        }
        consumeOne(player);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        for (WitherStorm storm : manager.active()) {
            if (player.equals(storm.target())) {
                storm.setTarget(null);
            }
        }
    }

    /**
     * Captures the pre-explosion state of every block a storm-fired {@link org.bukkit.entity.WitherSkull}
     * is about to destroy, so death/despawn world-restore reverts the crater. The skull is tagged with
     * its owning storm's id (see {@link WitherStorm#tick(long)}'s skull spawn); this handler runs before
     * the blocks break and records each into that storm's snapshot ({@link WitherStorm#snapshot()} is
     * idempotent, so overlap with consumption/corruption captures is harmless). Untagged explosions and
     * skulls with no matching active storm are ignored.
     */
    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        Entity entity = event.getEntity();
        if (entity == null) {
            return;
        }
        String stormId = entity.getPersistentDataContainer().get(keys.stormId, PersistentDataType.STRING);
        if (stormId == null) {
            return;
        }
        for (WitherStorm storm : manager.active()) {
            if (storm.id().toString().equals(stormId)) {
                // Spare tile entities, unbreakable blocks, protected worlds and anything the
                // summoner may not break; snapshot the rest so the crater is reverted.
                event.blockList().removeIf(block -> !storm.mayAlter(block));
                for (Block block : event.blockList()) {
                    storm.snapshot().record(block);
                }
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onAttack(PrePlayerAttackEntityEvent event) {
        routeCoreHit(event.getAttacked());
    }

    /**
     * Fallback core-hit path. Only a player's hit counts — directly or through a projectile they
     * shot — so mobs, the storm's own skulls, or explosions never chip away at the core.
     */
    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (attackingPlayer(event.getDamager()) == null) {
            return;
        }
        routeCoreHit(event.getEntity());
    }

    /** The player behind a damager (the damager itself, or a projectile's shooter), else null. */
    static Player attackingPlayer(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile
                && projectile.getShooter() instanceof Player shooter) {
            return shooter;
        }
        return null;
    }

    /** Lets restore work parked on an unloaded chunk resume once that chunk loads. */
    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        manager.restoreQueue().onChunkLoad(
                event.getWorld(), event.getChunk().getX(), event.getChunk().getZ());
    }

    // --- Internals ------------------------------------------------------------------------------

    /**
     * Routes a hit on the tagged core {@link Interaction} to its storm, once per server tick. Returns
     * quietly for any non-core entity or when no active storm matches the stored id.
     */
    private void routeCoreHit(Entity attacked) {
        if (!(attacked instanceof Interaction interaction)) {
            return;
        }
        var pdc = interaction.getPersistentDataContainer();
        if (!pdc.has(keys.core, PersistentDataType.STRING)) {
            return;
        }
        String stormId = pdc.get(keys.stormId, PersistentDataType.STRING);
        if (stormId == null) {
            return;
        }

        long tick = interaction.getServer().getCurrentTick();
        String dedupeKey = stormId + '@' + tick;
        if (dedupeKey.equals(lastRoutedKey)) {
            return; // already routed this swing via the other event path this tick
        }

        for (WitherStorm storm : manager.active()) {
            if (storm.id().toString().equals(stormId)) {
                storm.damage(config.coreDamagePerHit());
                lastRoutedKey = dedupeKey;
                return;
            }
        }
    }

    private void consumeOne(Player player) {
        var inventory = player.getInventory();
        var inHand = inventory.getItemInMainHand();
        int amount = inHand.getAmount();
        if (amount <= 1) {
            inventory.setItemInMainHand(null);
        } else {
            inHand.setAmount(amount - 1);
        }
    }
}
