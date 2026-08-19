/*
 * TuesdayTwister - pure math for the storm's writhing tentacle segments.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.tuesdaytwister.storm;

import org.joml.Vector3f;

/**
 * Pure, deterministic geometry for a tentacle chain. Each tentacle is a vertical chain of segments
 * hanging below the storm's body; {@link #segmentOffset} returns where one segment sits relative to
 * the chain's anchor, combining a downward-and-out droop with a per-tick sine sway so the chain
 * appears to writhe. Kept free of Bukkit so it can be unit-tested.
 */
public final class Tentacles {

    private Tentacles() {
    }

    /**
     * The offset of one tentacle segment relative to its chain anchor.
     *
     * @param segmentIndex zero-based index of the segment down the chain (deeper = larger)
     * @param segmentCount total number of segments in the chain
     * @param tick current animation tick, driving the sway
     * @param reach how far the full chain hangs below the anchor, in blocks
     * @return the segment's offset; {@code y} droops downward, {@code x}/{@code z} sway outward
     */
    public static Vector3f segmentOffset(int segmentIndex, int segmentCount, long tick, double reach) {
        float y = -(segmentIndex + 1) * (float) (reach / segmentCount);
        float x = (float) (Math.sin((tick * 0.1) + segmentIndex * 0.6) * 0.4 * (segmentIndex + 1));
        float z = (float) (Math.cos((tick * 0.1) + segmentIndex * 0.6) * 0.4 * (segmentIndex + 1));
        return new Vector3f(x, y, z);
    }
}
