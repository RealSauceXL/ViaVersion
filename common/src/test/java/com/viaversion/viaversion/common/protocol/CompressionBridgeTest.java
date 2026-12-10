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

import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.common.PlatformTestBase;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.provider.CompressionHandlerProvider;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.ByteToMessageDecoder;
import io.netty.handler.codec.MessageToByteEncoder;
import java.util.List;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class CompressionBridgeTest extends PlatformTestBase {

    @Test
    void loginFinishedLeavesUncompressedAndAckIsMarked() throws Exception {
        // Inbound handlers must come before the embedded channel's own last handler, which collects what is read
        final EmbeddedChannel channel = new EmbeddedChannel(new ChannelDuplexHandler());
        channel.pipeline().addFirst("compress", new Compressor(64));
        channel.pipeline().addFirst("decompress", new Decompressor());
        final UserConnectionImpl user = new UserConnectionImpl(channel, false);
        final CompressionHandlerProvider provider = new CompressionHandlerProvider();
        Assertions.assertTrue(provider.bridgeLoginFinished(user));

        // Login finished, above the threshold so it gets deflated by the server's compressor
        final byte[] loginFinished = bytes(300, 1);
        channel.writeOutbound(Unpooled.wrappedBuffer(loginFinished));
        Assertions.assertArrayEquals(loginFinished, read((ByteBuf) channel.readOutbound()));

        // Everything after it is compressed as usual
        final byte[] next = bytes(10, 2);
        channel.writeOutbound(Unpooled.wrappedBuffer(next));
        final ByteBuf compressed = (ByteBuf) channel.readOutbound();
        Assertions.assertEquals(0, Types.VAR_INT.readPrimitive(compressed));
        Assertions.assertArrayEquals(next, read(compressed));

        // The uncompressed acknowledgement passes the decompressor
        final byte[] ack = bytes(1, 3);
        channel.writeInbound(Unpooled.wrappedBuffer(ack));
        Assertions.assertArrayEquals(ack, read((ByteBuf) channel.readInbound()));

        // And after it, compressed frames do as well
        provider.finishLoginBridge(user);
        final ByteBuf frame = Unpooled.buffer();
        Types.VAR_INT.writePrimitive(frame, 0);
        frame.writeBytes(next);
        channel.writeInbound(frame);
        Assertions.assertArrayEquals(next, read((ByteBuf) channel.readInbound()));
    }

    private static byte[] bytes(final int length, final int seed) {
        final byte[] bytes = new byte[length];
        for (int i = 0; i < length; i++) {
            bytes[i] = (byte) (i * seed);
        }
        return bytes;
    }

    private static byte[] read(final ByteBuf buf) {
        final byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        buf.release();
        return bytes;
    }

    // Like the game's compression handlers: a data length (0 when not compressed), then the (deflated) packet
    private static final class Compressor extends MessageToByteEncoder<ByteBuf> {
        private final int threshold;

        private Compressor(final int threshold) {
            this.threshold = threshold;
        }

        @Override
        protected void encode(final ChannelHandlerContext ctx, final ByteBuf msg, final ByteBuf out) {
            final byte[] data = new byte[msg.readableBytes()];
            msg.readBytes(data);
            if (data.length < threshold) {
                Types.VAR_INT.writePrimitive(out, 0);
                out.writeBytes(data);
                return;
            }
            Types.VAR_INT.writePrimitive(out, data.length);
            final Deflater deflater = new Deflater();
            deflater.setInput(data);
            deflater.finish();
            final byte[] buffer = new byte[data.length + 64];
            final int length = deflater.deflate(buffer);
            deflater.end();
            out.writeBytes(buffer, 0, length);
        }
    }

    private static final class Decompressor extends ByteToMessageDecoder {
        @Override
        protected void decode(final ChannelHandlerContext ctx, final ByteBuf in, final List<Object> out) throws Exception {
            final int dataLength = Types.VAR_INT.readPrimitive(in);
            if (dataLength == 0) {
                out.add(in.readBytes(in.readableBytes()));
                return;
            }
            final byte[] compressed = new byte[in.readableBytes()];
            in.readBytes(compressed);
            final Inflater inflater = new Inflater();
            inflater.setInput(compressed);
            final byte[] data = new byte[dataLength];
            inflater.inflate(data);
            inflater.end();
            out.add(Unpooled.wrappedBuffer(data));
        }
    }
}
