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
package com.viaversion.viaversion.protocols.v26_3to26_4.rewriter;

import com.viaversion.viaversion.api.data.entity.EntityTracker;
import com.viaversion.viaversion.api.minecraft.ChunkPosition;
import com.viaversion.viaversion.api.minecraft.chunks.Chunk;
import com.viaversion.viaversion.api.minecraft.chunks.ChunkSection;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.chunk.ChunkBiomesType1_21_5;
import com.viaversion.viaversion.api.type.types.chunk.ChunkBiomesType26_4;
import com.viaversion.viaversion.api.type.types.chunk.ChunkType26_1;
import com.viaversion.viaversion.api.type.types.chunk.ChunkType26_4;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.storage.ProtocolStorables26_4;
import com.viaversion.viaversion.rewriter.block.BlockRewriter1_21_5;
import com.viaversion.viaversion.util.MathUtil;

public final class BlockPacketRewriter26_4 extends BlockRewriter1_21_5<ClientboundPacket26_3> {

    private final Protocol26_3To26_4 protocol;

    public BlockPacketRewriter26_4(final Protocol26_3To26_4 protocol) {
        super(protocol, ChunkType26_1::new, ChunkType26_4::new);
        this.protocol = protocol;
    }

    public void registerChunksBiomes() {
        protocol.registerClientbound(ClientboundPackets26_3.CHUNKS_BIOMES, wrapper -> {
            final EntityTracker tracker = protocol.getEntityRewriter().tracker(wrapper.user());
            final int sections = tracker.currentWorldSectionHeight();
            final int globalPaletteBiomeBits = MathUtil.ceilLog2(tracker.biomesSent());
            final Type<DataPalette[]> biomesType = new ChunkBiomesType1_21_5(sections, globalPaletteBiomeBits);
            final Type<DataPalette[]> newBiomesType = new ChunkBiomesType26_4(sections, globalPaletteBiomeBits);
            final ProtocolStorables26_4 storables = wrapper.user().storables(protocol);
            final long seed = storables.hashedSeed();

            final int size = wrapper.passthrough(Types.VAR_INT);
            for (int i = 0; i < size; i++) {
                final ChunkPosition position = wrapper.passthrough(Types.CHUNK_POSITION);
                final DataPalette[] biomes = wrapper.read(biomesType);
                wrapper.write(newBiomesType, BiomeZoomer.zoom(biomes, position.chunkX(), position.chunkZ(), tracker.currentMinY(), seed));
            }
        });
    }

    @Override
    public Chunk handleChunk1_18(final PacketWrapper wrapper) {
        final Chunk chunk = super.handleChunk1_18(wrapper);
        final ChunkSection[] sections = chunk.getSections();
        final DataPalette[] noiseBiomes = new DataPalette[sections.length];
        for (int i = 0; i < sections.length; i++) {
            noiseBiomes[i] = sections[i].palette(PaletteType.BIOMES);
        }

        final ProtocolStorables26_4 storables = wrapper.user().storables(protocol);
        final int minY = protocol.getEntityRewriter().tracker(wrapper.user()).currentMinY();
        final DataPalette[] biomes = BiomeZoomer.zoom(noiseBiomes, chunk.getX(), chunk.getZ(), minY, storables.hashedSeed());
        for (int i = 0; i < sections.length; i++) {
            sections[i].addPalette(PaletteType.BIOMES, biomes[i]);
        }
        return chunk;
    }
}
