/*
 * TuesdayTwister - the /twister command: spawn, despawn, give, list, info, reload.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.xpfarm.tuesdaytwister.TuesdayTwisterPlugin;
import org.xpfarm.tuesdaytwister.config.TwisterConfig;
import org.xpfarm.tuesdaytwister.item.SummonItem;
import org.xpfarm.tuesdaytwister.storm.SpawnPlacement;
import org.xpfarm.tuesdaytwister.storm.StormManager;
import org.xpfarm.tuesdaytwister.storm.WitherStorm;

/**
 * Executor and tab-completer for {@code /twister}. Six subcommands split across two permissions:
 * {@code spawn}, {@code give}, and {@code info} require {@code tuesdaytwister.summon}; {@code despawn},
 * {@code list}, and {@code reload} require {@code tuesdaytwister.admin}. Coordinate parsing for
 * {@code spawn x y z} is delegated to the pure {@link LocationArgs}.
 *
 * <p>Bedrock-safe: the only inputs are the command arguments (typed identically on Java and Bedrock)
 * and every reply is a plain Adventure {@link Component} — no chat-prompt follow-ups, anvil text, or
 * Java-only GUIs.
 */
public final class TwisterCommand implements CommandExecutor, TabCompleter {

    private static final String PERM_SUMMON = "tuesdaytwister.summon";
    private static final String PERM_ADMIN = "tuesdaytwister.admin";

    private static final List<String> SUBCOMMANDS =
            List.of("spawn", "despawn", "give", "list", "info", "reload");

    private final TuesdayTwisterPlugin plugin;
    private final StormManager manager;
    private final TwisterConfig config;
    private final SummonItem summonItem;

    public TwisterCommand(TuesdayTwisterPlugin plugin, StormManager manager, TwisterConfig config,
            SummonItem summonItem) {
        this.plugin = plugin;
        this.manager = manager;
        this.config = config;
        this.summonItem = summonItem;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = LocationArgs.subcommand(args);
        switch (sub) {
            case "spawn" -> spawn(sender, args);
            case "despawn" -> despawn(sender, args);
            case "give" -> give(sender, args);
            case "list" -> list(sender);
            case "info" -> info(sender);
            case "reload" -> reload(sender);
            case "" -> usage(sender);
            default -> {
                send(sender, "Unknown subcommand '" + sub + "'.", NamedTextColor.RED);
                usage(sender);
            }
        }
        return true;
    }

    // --- Subcommands ----------------------------------------------------------------------------

    private void spawn(CommandSender sender, String[] args) {
        if (!require(sender, PERM_SUMMON)) {
            return;
        }
        Optional<int[]> coords = LocationArgs.parseXYZ(args, 1);
        Location where;
        if (coords.isPresent()) {
            World world = resolveWorld(sender, args, 4);
            if (world == null) {
                send(sender, "Unknown world. Usage: /twister spawn <x> <y> <z> [world]",
                        NamedTextColor.RED);
                return;
            }
            int[] xyz = coords.get();
            where = new Location(world, xyz[0] + 0.5, xyz[1], xyz[2] + 0.5);
        } else if (sender instanceof Player player) {
            where = SpawnPlacement.forSummoner(player.getLocation(),
                    config.spawnOffsetDistance(), config.spawnOffsetHeight());
        } else {
            send(sender, "Console must supply coordinates: /twister spawn <x> <y> <z> [world]",
                    NamedTextColor.RED);
            return;
        }

        // A player's storm is attributed to them (claim/region checks); console spawns are not.
        Optional<WitherStorm> storm = manager.spawn(where,
                sender instanceof Player p ? p.getUniqueId() : null);
        if (storm.isEmpty()) {
            send(sender, "The storm cap (" + config.maxActiveStorms()
                    + ") is already reached. Despawn one first.", NamedTextColor.RED);
            return;
        }
        send(sender, "Summoned a Wither Storm (" + shortId(storm.get()) + ") at "
                + where.getBlockX() + " " + where.getBlockY() + " " + where.getBlockZ() + ".",
                NamedTextColor.LIGHT_PURPLE);
    }

    private void despawn(CommandSender sender, String[] args) {
        if (!require(sender, PERM_ADMIN)) {
            return;
        }
        int count = manager.active().size();
        if (count == 0) {
            send(sender, "No active storms to despawn.", NamedTextColor.YELLOW);
            return;
        }
        if (args.length >= 2 && args[1].equalsIgnoreCase("all")) {
            manager.despawnAll();
            send(sender, "Despawned all " + count + " storm(s).", NamedTextColor.LIGHT_PURPLE);
            return;
        }
        if (sender instanceof Player player) {
            Optional<WitherStorm> nearest = manager.nearest(player.getLocation());
            if (nearest.isEmpty()) {
                send(sender, "No storm in your world. Use /twister despawn all.", NamedTextColor.YELLOW);
                return;
            }
            manager.despawn(nearest.get());
            send(sender, "Despawned the nearest storm (" + shortId(nearest.get()) + ").",
                    NamedTextColor.LIGHT_PURPLE);
            return;
        }
        manager.despawnAll();
        send(sender, "Despawned all " + count + " storm(s).", NamedTextColor.LIGHT_PURPLE);
    }

    private void give(CommandSender sender, String[] args) {
        if (!require(sender, PERM_SUMMON)) {
            return;
        }
        Player recipient;
        if (args.length >= 2) {
            recipient = plugin.getServer().getPlayerExact(args[1]);
            if (recipient == null) {
                send(sender, "Player '" + args[1] + "' is not online.", NamedTextColor.RED);
                return;
            }
        } else if (sender instanceof Player player) {
            recipient = player;
        } else {
            send(sender, "Console must name a player: /twister give <player>", NamedTextColor.RED);
            return;
        }
        ItemStack item = summonItem.create();
        recipient.getInventory().addItem(item).values()
                .forEach(overflow -> recipient.getWorld().dropItemNaturally(
                        recipient.getLocation(), overflow));
        send(sender, "Gave a Command Block Book to " + recipient.getName() + ".",
                NamedTextColor.LIGHT_PURPLE);
        if (!recipient.equals(sender)) {
            send(recipient, "You received a Command Block Book. Right-click to summon a Wither Storm.",
                    NamedTextColor.LIGHT_PURPLE);
        }
    }

    private void list(CommandSender sender) {
        if (!require(sender, PERM_ADMIN)) {
            return;
        }
        var storms = manager.active();
        if (storms.isEmpty()) {
            send(sender, "No active storms.", NamedTextColor.YELLOW);
            return;
        }
        send(sender, "Active storms (" + storms.size() + "):", NamedTextColor.LIGHT_PURPLE);
        for (WitherStorm storm : storms) {
            send(sender, "  " + shortId(storm) + " - " + storm.phase().name().toLowerCase(Locale.ROOT)
                    + " - " + String.format(Locale.ROOT, "%.1f hp", storm.health()),
                    NamedTextColor.GRAY);
        }
    }

    private void info(CommandSender sender) {
        if (!require(sender, PERM_SUMMON)) {
            return;
        }
        if (!(sender instanceof Player player)) {
            send(sender, "Only players can query the nearest storm.", NamedTextColor.RED);
            return;
        }
        Optional<WitherStorm> nearest = manager.nearest(player.getLocation());
        if (nearest.isEmpty()) {
            send(sender, "No storm in your world.", NamedTextColor.YELLOW);
            return;
        }
        WitherStorm storm = nearest.get();
        Location center = storm.center();
        send(sender, "Nearest storm " + shortId(storm) + ": phase "
                + storm.phase().name().toLowerCase(Locale.ROOT)
                + ", " + String.format(Locale.ROOT, "%.1f hp", storm.health())
                + ", at " + center.getBlockX() + " " + center.getBlockY() + " " + center.getBlockZ()
                + (storm.coreExposed() ? " (core exposed!)" : ""),
                NamedTextColor.LIGHT_PURPLE);
    }

    private void reload(CommandSender sender) {
        if (!require(sender, PERM_ADMIN)) {
            return;
        }
        plugin.reload();
        send(sender, "TuesdayTwister configuration reloaded.", NamedTextColor.LIGHT_PURPLE);
    }

    // --- Tab completion -------------------------------------------------------------------------

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias,
            String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (String sub : SUBCOMMANDS) {
                if (sub.startsWith(prefix) && sender.hasPermission(permissionFor(sub))) {
                    out.add(sub);
                }
            }
            return out;
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("give") && sender.hasPermission(PERM_SUMMON)) {
                List<String> names = new ArrayList<>();
                String prefix = args[1].toLowerCase(Locale.ROOT);
                for (Player p : plugin.getServer().getOnlinePlayers()) {
                    if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                        names.add(p.getName());
                    }
                }
                return names;
            }
            if (sub.equals("despawn") && sender.hasPermission(PERM_ADMIN)
                    && "all".startsWith(args[1].toLowerCase(Locale.ROOT))) {
                return List.of("all");
            }
        }
        return List.of();
    }

    // --- Helpers --------------------------------------------------------------------------------

    private static String permissionFor(String sub) {
        return switch (sub) {
            case "despawn", "list", "reload" -> PERM_ADMIN;
            default -> PERM_SUMMON;
        };
    }

    private boolean require(CommandSender sender, String permission) {
        if (sender.hasPermission(permission)) {
            return true;
        }
        send(sender, "You lack permission (" + permission + ") to do that.", NamedTextColor.RED);
        return false;
    }

    private World resolveWorld(CommandSender sender, String[] args, int worldArg) {
        if (args.length > worldArg) {
            return plugin.getServer().getWorld(args[worldArg]);
        }
        if (sender instanceof Player player) {
            return player.getWorld();
        }
        List<World> worlds = plugin.getServer().getWorlds();
        return worlds.isEmpty() ? null : worlds.get(0);
    }

    private void usage(CommandSender sender) {
        send(sender, "/twister <spawn [x y z] [world] | despawn [all] | give [player] | list "
                + "| info | reload>", NamedTextColor.GRAY);
    }

    private static String shortId(WitherStorm storm) {
        return storm.id().toString().substring(0, 8);
    }

    private static void send(CommandSender sender, String message, NamedTextColor color) {
        sender.sendMessage(Component.text(message, color));
    }
}
