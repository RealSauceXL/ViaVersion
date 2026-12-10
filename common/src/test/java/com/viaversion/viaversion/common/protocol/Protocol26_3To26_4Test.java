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
package com.viaversion.viaversion.common.protocol;

import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.common.PlatformTestBase;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.exception.CancelDecoderException;
import com.viaversion.viaversion.protocol.ProtocolPipelineImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.protocol.version.VersionProvider;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class Protocol26_3To26_4Test extends PlatformTestBase {

    @Test
    void handshakeBuildsPipeline() throws Exception {
        final VersionProvider previous = Via.getManager().getProviders().get(VersionProvider.class);
        Via.getManager().getProviders().use(VersionProvider.class, connection -> ProtocolVersion.v26_3);
        try {
            handshake();
        } finally {
            Via.getManager().getProviders().use(VersionProvider.class, previous);
        }
    }

    private void handshake() throws Exception {
        final UserConnectionImpl user = new UserConnectionImpl(new EmbeddedChannel(new ChannelInboundHandlerAdapter()), false);
        new ProtocolPipelineImpl(user);
        final ByteBuf buf = Unpooled.buffer();
        Types.VAR_INT.writePrimitive(buf, 0); // Packet id
        Types.VAR_INT.writePrimitive(buf, ProtocolVersion.v26_4.getVersion());
        Types.STRING.write(buf, "127.0.0.1");
        Types.UNSIGNED_SHORT.write(buf, 25565);
        Types.VAR_INT.writePrimitive(buf, 2); // Login
        user.transformServerbound(buf, CancelDecoderException::generate);
        Assertions.assertTrue(user.getProtocolInfo().getPipeline().contains(Protocol26_3To26_4.class));
    }
}
