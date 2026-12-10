/*
 * This file is part of ViaVersion - https://github.com/ViaVersion/ViaVersion
 * Copyright (C) 2016-2026 ViaVersion and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.viaversion.viaversion.protocols.v26_3to26_4.storage;

import com.viaversion.viaversion.connection.ProtocolStorablesBase;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;

public final class ProtocolStorables26_4 extends ProtocolStorablesBase {

    private final Int2IntMap headYaws = new Int2IntOpenHashMap(); // Float bits; the shaded fastutil has no float maps
    private long hashedSeed;

    public ProtocolStorables26_4() {
        headYaws.defaultReturnValue(Float.floatToRawIntBits(Float.NaN));
    }

    /**
     * Returns the hashed world seed sent in the last login or respawn packet, used for biome zooming.
     *
     * @return hashed world seed
     */
    public long hashedSeed() {
        return hashedSeed;
    }

    public void setHashedSeed(final long hashedSeed) {
        this.hashedSeed = hashedSeed;
    }

    public void setHeadYaw(final int entityId, final float headYaw) {
        headYaws.put(entityId, Float.floatToRawIntBits(headYaw));
    }

    /**
     * Returns the last known head yaw of the entity, or NaN if unknown.
     *
     * @param entityId entity id
     * @return head yaw in degrees, or NaN
     */
    public float headYaw(final int entityId) {
        return Float.intBitsToFloat(headYaws.get(entityId));
    }

    public void removeHeadYaw(final int entityId) {
        headYaws.remove(entityId);
    }

    public void clearHeadYaws() {
        headYaws.clear();
    }
}
