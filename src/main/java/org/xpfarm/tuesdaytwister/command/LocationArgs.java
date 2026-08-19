/*
 * TuesdayTwister - pure parsing helpers for the /twister command arguments.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.command;

import java.util.Locale;
import java.util.Optional;

/**
 * Pure, side-effect-free parsing of the raw {@code String[]} arguments Bukkit hands a command: the
 * {@code x y z} coordinate triple for {@code /twister spawn} and the leading subcommand token.
 * Extracted from {@link TwisterCommand} so the fiddly integer/bounds logic is unit-testable without a
 * live server.
 */
public final class LocationArgs {

    private LocationArgs() {
    }

    /**
     * Parses three integers at {@code args[from]}, {@code args[from + 1]}, {@code args[from + 2]} into
     * an {@code [x, y, z]} array, or returns {@link Optional#empty()} when fewer than three arguments
     * remain from {@code from} or any of the three is not a valid integer.
     */
    public static Optional<int[]> parseXYZ(String[] args, int from) {
        if (args == null || from < 0 || from + 3 > args.length) {
            return Optional.empty();
        }
        int[] xyz = new int[3];
        for (int i = 0; i < 3; i++) {
            try {
                xyz[i] = Integer.parseInt(args[from + i]);
            } catch (NumberFormatException e) {
                return Optional.empty();
            }
        }
        return Optional.of(xyz);
    }

    /**
     * The leading subcommand token, lower-cased in {@link Locale#ROOT}, or the empty string when no
     * arguments were given.
     */
    public static String subcommand(String[] args) {
        return args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
    }
}
