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

import com.viaversion.viaversion.api.minecraft.entities.EntityType;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.types.EntityDataTypes26_3;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.storage.ProtocolStorables26_4;
import com.viaversion.viaversion.rewriter.EntityRewriter;

public final class EntityPacketRewriter26_4 extends EntityRewriter<ClientboundPacket26_3, Protocol26_3To26_4> {

    private static final int LINEAR_PATH = 0;
    private static final int STEPPED_PATH = 1;
    private static final int CANCEL_USE_ITEM_ACTION = 7;

    public EntityPacketRewriter26_4(final Protocol26_3To26_4 protocol) {
        super(protocol);
    }

    @Override
    public void registerPackets() {
        // The seed (only used for biome zooming, now done by the server) and the debug world flag were removed
        protocol.appendClientbound(ClientboundPackets26_3.LOGIN, this::handleSpawnInfo);
        protocol.appendClientbound(ClientboundPackets26_3.RESPAWN, this::handleSpawnInfo);

        // Steps can now start right away instead of queueing after the current interpolation; 26.3 always queued
        protocol.registerClientbound(ClientboundPackets26_3.MOVE_ENTITY_POS, this::handleMoveEntity);
        protocol.registerClientbound(ClientboundPackets26_3.MOVE_ENTITY_POS_ROT, this::handleMoveEntity);

        protocol.registerClientbound(ClientboundPackets26_3.ENTITY_POSITION_SYNC, wrapper -> {
            final int entityId = wrapper.passthrough(Types.VAR_INT);
            final int pathType = wrapper.passthrough(Types.VAR_INT);
            if (pathType == LINEAR_PATH) {
                passthroughVec3(wrapper);
            } else if (pathType == STEPPED_PATH) {
                final int steps = wrapper.passthrough(Types.VAR_INT);
                for (int i = 0; i < steps; i++) {
                    passthroughVec3(wrapper);
                    wrapper.passthrough(Types.VAR_INT); // Tick offset
                }
                wrapper.write(Types.BOOLEAN, false); // Start immediately
            }

            final float yRot = wrapper.passthrough(Types.FLOAT);
            wrapper.passthrough(Types.FLOAT); // X rot
            final ProtocolStorables26_4 storables = wrapper.user().storables(protocol);
            final float headYaw = storables.headYaw(entityId);
            wrapper.write(Types.FLOAT, Float.isNaN(headYaw) ? yRot : headYaw);
        });

        protocol.appendClientbound(ClientboundPackets26_3.ADD_ENTITY, wrapper -> {
            final int entityId = wrapper.get(Types.VAR_INT, 0);
            final byte headYaw = wrapper.get(Types.BYTE, 2);
            final ProtocolStorables26_4 storables = wrapper.user().storables(protocol);
            storables.setHeadYaw(entityId, angle(headYaw));
        });
        protocol.registerClientbound(ClientboundPackets26_3.ROTATE_HEAD, wrapper -> {
            final int entityId = wrapper.passthrough(Types.VAR_INT);
            final byte headYaw = wrapper.passthrough(Types.BYTE);
            final ProtocolStorables26_4 storables = wrapper.user().storables(protocol);
            storables.setHeadYaw(entityId, angle(headYaw));
        });
        protocol.appendClientbound(ClientboundPackets26_3.REMOVE_ENTITIES, wrapper -> {
            final int[] entityIds = wrapper.get(Types.VAR_INT_ARRAY_PRIMITIVE, 0);
            final ProtocolStorables26_4 storables = wrapper.user().storables(protocol);
            for (final int entityId : entityIds) {
                storables.removeHeadYaw(entityId);
            }
        });

        protocol.registerServerbound(ServerboundPackets26_3.PLAYER_ACTION, wrapper -> {
            final int action = wrapper.read(Types.VAR_INT);
            if (action == CANCEL_USE_ITEM_ACTION) {
                // 26.3 has no way to cancel using an item, the client stops locally (e.g. when pausing)
                wrapper.cancel();
                return;
            }

            wrapper.write(Types.VAR_INT, action > CANCEL_USE_ITEM_ACTION ? action - 1 : action);
        });
    }

    private void handleSpawnInfo(final PacketWrapper wrapper) {
        wrapper.rewindReader(2); // Seed and game mode, already passed through by the shared handler
        final long seed = wrapper.read(Types.LONG);
        wrapper.passthrough(Types.VAR_INT); // Game mode
        wrapper.passthrough(Types.OPTIONAL_VAR_INT); // Previous game mode
        wrapper.read(Types.BOOLEAN); // Debug

        final ProtocolStorables26_4 storables = wrapper.user().storables(protocol);
        storables.setHashedSeed(seed);
        storables.clearHeadYaws();
    }

    private void handleMoveEntity(final PacketWrapper wrapper) {
        wrapper.passthrough(Types.VAR_INT); // Entity id
        final int properties = wrapper.passthrough(Types.VAR_INT);
        final int stepCount = properties >>> 1;
        if (stepCount > 0) {
            wrapper.write(Types.BOOLEAN, false); // Start immediately
        }
    }

    private static void passthroughVec3(final PacketWrapper wrapper) {
        wrapper.passthrough(Types.DOUBLE);
        wrapper.passthrough(Types.DOUBLE);
        wrapper.passthrough(Types.DOUBLE);
    }

    private static float angle(final byte angle) {
        return angle * 360F / 256F;
    }

    @Override
    protected void registerRewrites() {
        final EntityDataTypes26_3 entityDataTypes = protocol.mappedTypes().entityDataTypes();
        dataTypeMapper().register();
        registerEntityDataTypeHandler(
            entityDataTypes.itemType,
            entityDataTypes.blockStateType,
            entityDataTypes.optionalBlockStateType,
            entityDataTypes.particleType,
            entityDataTypes.particlesType,
            entityDataTypes.componentType,
            entityDataTypes.optionalComponentType
        );

        // Frostbite conversion flag inserted after the drowned conversion flag
        filter().type(EntityTypes26_4.ZOMBIE).addIndex(19);
    }

    @Override
    public EntityType typeFromId(final int type) {
        return EntityTypes26_4.getTypeFromId(type);
    }
}
