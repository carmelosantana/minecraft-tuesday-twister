/*
 * TuesdayTwister - tests that only a player's hit (direct or projectile) is routed to the core.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.listener;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.WitherSkull;
import org.junit.jupiter.api.Test;

class StormListenerTest {

    /** A dynamic-proxy stand-in for a Bukkit entity interface; getShooter returns {@code shooter}. */
    @SuppressWarnings("unchecked")
    private static <T> T fake(Class<T> type, Object shooter) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getShooter" -> shooter;
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> type.getSimpleName();
                    default -> null;
                });
    }

    @Test
    void directPlayerHitCounts() {
        Player player = fake(Player.class, null);
        assertSame(player, StormListener.attackingPlayer(player));
    }

    @Test
    void playerProjectileCounts() {
        Player player = fake(Player.class, null);
        Entity arrow = fake(Arrow.class, player);
        assertSame(player, StormListener.attackingPlayer(arrow));
    }

    @Test
    void mobsAndUnownedProjectilesDoNot() {
        assertNull(StormListener.attackingPlayer(fake(Skeleton.class, null)));
        assertNull(StormListener.attackingPlayer(fake(WitherSkull.class, null)));
        Skeleton skeleton = fake(Skeleton.class, null);
        assertNull(StormListener.attackingPlayer(fake(Arrow.class, skeleton)));
    }
}
