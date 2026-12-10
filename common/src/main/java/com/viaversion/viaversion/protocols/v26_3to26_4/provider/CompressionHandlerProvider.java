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
package com.viaversion.viaversion.protocols.v26_3to26_4.provider;

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.platform.providers.Provider;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import io.netty.handler.codec.MessageToMessageDecoder;
import io.netty.handler.codec.MessageToMessageEncoder;
import java.util.List;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Bridges the login compression handshake between 26.3 servers and 26.4 clients.
 * <p>
 * A 26.3 server turns compression on right after sending the compression packet, so its login finished packet is
 * compressed and it expects the client's login acknowledgement to be compressed as well. A 26.4 client only stores the
 * threshold from that packet and turns compression on when the login finished packet says so: it reads that packet
 * uncompressed and sends its acknowledgement uncompressed, compressing everything after it.
 * <p>
 * The server's own compression handlers stay where they are (they can't be removed and added back). Instead, two
 * short-lived handlers sit next to them: one after the compressor that turns the login finished packet back into an
 * uncompressed frame, and one before the decompressor that marks the uncompressed acknowledgement as such (data length 0).
 * Platforms with different handler names override the name methods.
 */
public class CompressionHandlerProvider implements Provider {

    private static final String UNCOMPRESS_LOGIN_FINISHED = "via-26_4-uncompress-login-finished";
    private static final String MARK_LOGIN_ACK = "via-26_4-mark-login-ack";

    public String compressorName() {
        return "compress";
    }

    public String decompressorName() {
        return "decompress";
    }

    /**
     * Makes the next frame the compressor writes (the login finished packet) go out uncompressed, and the frames read
     * until {@link #finishLoginBridge(UserConnection)} pass the decompressor as uncompressed frames.
     * Must be called on the channel's event loop, while the login finished packet is being written.
     *
     * @param connection user connection
     * @return whether the compression handlers were found
     */
    public boolean bridgeLoginFinished(final UserConnection connection) {
        final Channel channel = connection.getChannel();
        if (channel == null) {
            return false;
        }

        final ChannelPipeline pipeline = channel.pipeline();
        if (pipeline.get(compressorName()) == null || pipeline.get(decompressorName()) == null) {
            Via.getPlatform().getLogger().warning("Could not find the compression handlers (" + compressorName() + ", " + decompressorName()
                + ") in the pipeline " + pipeline.names() + "; the 26.4 client will likely fail to log in");
            return false;
        }

        // Outbound runs from the tail to the head, so "before" the compressor means after it in the outbound direction
        pipeline.addBefore(compressorName(), UNCOMPRESS_LOGIN_FINISHED, new UncompressOnceHandler());
        pipeline.addBefore(decompressorName(), MARK_LOGIN_ACK, new MarkUncompressedHandler());
        return true;
    }

    /**
     * Stops marking read frames as uncompressed, to be called once the login acknowledgement has been read.
     *
     * @param connection user connection
     */
    public void finishLoginBridge(final UserConnection connection) {
        final Channel channel = connection.getChannel();
        if (channel != null && channel.pipeline().get(MARK_LOGIN_ACK) != null) {
            channel.pipeline().remove(MARK_LOGIN_ACK);
        }
    }

    /**
     * Turns one compressed frame back into an uncompressed one, then removes itself.
     */
    private static final class UncompressOnceHandler extends MessageToMessageEncoder<ByteBuf> {

        private UncompressOnceHandler() {
            super(ByteBuf.class);
        }

        @Override
        protected void encode(final ChannelHandlerContext ctx, final ByteBuf msg, final List<Object> out) {
            ctx.pipeline().remove(this);

            final int dataLength = Types.VAR_INT.readPrimitive(msg);
            if (dataLength == 0) {
                out.add(msg.retain());
                return;
            }

            final byte[] compressed = new byte[msg.readableBytes()];
            msg.readBytes(compressed);
            final byte[] data = new byte[dataLength];
            final Inflater inflater = new Inflater();
            try {
                inflater.setInput(compressed);
                if (inflater.inflate(data) != dataLength) {
                    throw new EncoderException("Badly compressed login finished packet");
                }
            } catch (final DataFormatException e) {
                throw new EncoderException(e);
            } finally {
                inflater.end();
            }
            out.add(Unpooled.wrappedBuffer(data));
        }
    }

    /**
     * Prefixes read frames with a data length of 0, the compression format's marker for an uncompressed frame.
     */
    private static final class MarkUncompressedHandler extends MessageToMessageDecoder<ByteBuf> {

        private MarkUncompressedHandler() {
            super(ByteBuf.class);
        }

        @Override
        protected void decode(final ChannelHandlerContext ctx, final ByteBuf msg, final List<Object> out) {
            if (!msg.isReadable()) {
                throw new DecoderException("Empty frame");
            }
            final ByteBuf marker = ctx.alloc().buffer(1).writeByte(0);
            out.add(Unpooled.wrappedBuffer(marker, msg.retain()));
        }
    }
}
