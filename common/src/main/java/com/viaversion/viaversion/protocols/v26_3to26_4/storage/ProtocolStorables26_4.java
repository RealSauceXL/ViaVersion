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
import io.netty.channel.ChannelHandler;
import it.unimi.dsi.fastutil.ints.Int2FloatMap;
import it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap;
import org.checkerframework.checker.nullness.qual.Nullable;

public final class ProtocolStorables26_4 extends ProtocolStorablesBase {

    private final Int2FloatMap headYaws = new Int2FloatOpenHashMap();
    private long hashedSeed;
    private PausedCompression pausedCompression;

    public ProtocolStorables26_4() {
        headYaws.defaultReturnValue(Float.NaN);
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
        headYaws.put(entityId, headYaw);
    }

    /**
     * Returns the last known head yaw of the entity, or NaN if unknown.
     *
     * @param entityId entity id
     * @return head yaw in degrees, or NaN
     */
    public float headYaw(final int entityId) {
        return headYaws.get(entityId);
    }

    public void removeHeadYaw(final int entityId) {
        headYaws.remove(entityId);
    }

    public void clearHeadYaws() {
        headYaws.clear();
    }

    public @Nullable PausedCompression pausedCompression() {
        return pausedCompression;
    }

    public void setPausedCompression(@Nullable final PausedCompression pausedCompression) {
        this.pausedCompression = pausedCompression;
    }

    /**
     * Compression handlers taken out of the pipeline while the login finish and acknowledgement packets pass uncompressed.
     *
     * @param compressor           compressor handler
     * @param compressorName       compressor handler name
     * @param compressorAnchor     name of the handler the compressor sat after
     * @param decompressor         decompressor handler
     * @param decompressorName     decompressor handler name
     * @param decompressorAnchor   name of the handler the decompressor sat after
     */
    public record PausedCompression(ChannelHandler compressor, String compressorName, String compressorAnchor,
                                    ChannelHandler decompressor, String decompressorName, String decompressorAnchor) {
    }
}
