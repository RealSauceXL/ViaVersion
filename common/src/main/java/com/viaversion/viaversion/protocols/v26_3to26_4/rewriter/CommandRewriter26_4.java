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

import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.rewriter.CommandRewriter;
import com.viaversion.viaversion.util.Key;

/**
 * 26.4 sends argument types from a registry sorted by name, without the brigadier namespace, and custom suggestions
 * as ids of the new command_suggestion_type registry. Several arguments gained data.
 */
public final class CommandRewriter26_4 extends CommandRewriter<ClientboundPacket26_3> {

    // command_suggestion_type registry ids
    private static final int ASK_SERVER = 0;
    private static final int AVAILABLE_SOUNDS = 1;
    private static final int SUMMONABLE_ENTITIES = 2;
    private static final int POST_EFFECTS = 3;
    // context_key_set registry ids, matching what the 26.4 server uses for these arguments in its own commands
    private static final int CHEST_CONTEXT = 2;
    private static final int COMMAND_PREDICATE_CONTEXT = 3;
    private static final int COMMAND_MODIFIER_CONTEXT = 4;
    private static final int COMMAND_SLOT_SOURCE_CONTEXT = 5;
    private static final int COMMAND_COMPUTE_ENTITY_CONTEXT = 8;

    public CommandRewriter26_4(final Protocol26_3To26_4 protocol) {
        super(protocol);

        parserHandlers.put("minecraft:time", wrapper -> {
            final int minimum = wrapper.read(Types.INT);
            wrapper.write(Types.BYTE, (byte) 1); // Min present, no max
            wrapper.write(Types.INT, minimum);
        });
        parserHandlers.put("minecraft:score_holder", wrapper -> {
            final byte flags = wrapper.read(Types.BYTE);
            wrapper.write(Types.BOOLEAN, (flags & 1) != 0); // Allows multiple
        });
        parserHandlers.put("minecraft:vec2", wrapper -> wrapper.write(Types.BOOLEAN, true)); // Center correct
        parserHandlers.put("minecraft:vec3", wrapper -> wrapper.write(Types.BOOLEAN, true)); // Center correct
        parserHandlers.put("minecraft:loot_table", wrapper -> wrapper.write(Types.VAR_INT, CHEST_CONTEXT));
        parserHandlers.put("minecraft:loot_predicate", wrapper -> wrapper.write(Types.VAR_INT, COMMAND_PREDICATE_CONTEXT));
        parserHandlers.put("minecraft:loot_modifier", wrapper -> wrapper.write(Types.VAR_INT, COMMAND_MODIFIER_CONTEXT));
        parserHandlers.put("minecraft:slot_source", wrapper -> wrapper.write(Types.VAR_INT, COMMAND_SLOT_SOURCE_CONTEXT));
        parserHandlers.put("minecraft:context_float_provider", wrapper -> wrapper.write(Types.VAR_INT, COMMAND_COMPUTE_ENTITY_CONTEXT));
        parserHandlers.put("minecraft:context_int_provider", wrapper -> wrapper.write(Types.VAR_INT, COMMAND_COMPUTE_ENTITY_CONTEXT));
    }

    @Override
    public void handle1_19(final PacketWrapper wrapper) {
        final int size = wrapper.passthrough(Types.VAR_INT);
        for (int i = 0; i < size; i++) {
            final byte flags = wrapper.passthrough(Types.BYTE);
            wrapper.passthrough(Types.VAR_INT_ARRAY_PRIMITIVE); // Children indices
            if ((flags & 0x08) != 0) {
                wrapper.passthrough(Types.VAR_INT); // Redirect node index
            }

            final byte nodeType = (byte) (flags & 0x03);
            if (nodeType == 1 || nodeType == 2) { // Literal/argument node
                wrapper.passthrough(Types.STRING); // Name
            }

            if (nodeType != 2) {
                continue;
            }

            final int argumentTypeId = wrapper.read(Types.VAR_INT);
            final String argumentType = argumentType(argumentTypeId);
            if (argumentType == null) {
                // Unknown modded argument type the client can't read either, keep it out of bounds
                wrapper.write(Types.VAR_INT, argumentTypeId - protocol.getMappingData().getArgumentTypeMappings().size()
                    + protocol.getMappingData().getArgumentTypeMappings().mappedSize());
            } else if (argumentType.equals("brigadier:string")) {
                // Single string type with a mode turned into three types
                final int mode = wrapper.read(Types.VAR_INT);
                final String mappedType = switch (mode) {
                    case 0 -> "word";
                    case 2 -> "greedy_string";
                    default -> "quoted_string";
                };
                wrapper.write(Types.VAR_INT, mappedArgumentTypeId(mappedType));
            } else {
                wrapper.write(Types.VAR_INT, mappedArgumentTypeId(handleArgumentType(argumentType)));
                handleArgument(wrapper, argumentType);
            }

            if ((flags & 0x10) != 0) {
                final String suggestionType = wrapper.read(Types.STRING);
                wrapper.write(Types.VAR_INT, suggestionTypeId(suggestionType));
            }
        }

        wrapper.passthrough(Types.VAR_INT); // Root node index
    }

    private static int suggestionTypeId(final String suggestionType) {
        return switch (Key.stripMinecraftNamespace(suggestionType)) {
            case "available_sounds" -> AVAILABLE_SOUNDS;
            case "summonable_entities" -> SUMMONABLE_ENTITIES;
            case "post_effects" -> POST_EFFECTS;
            default -> ASK_SERVER;
        };
    }
}
