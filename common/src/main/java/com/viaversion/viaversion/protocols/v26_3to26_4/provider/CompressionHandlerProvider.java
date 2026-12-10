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
import com.viaversion.viaversion.protocols.v26_3to26_4.storage.ProtocolStorables26_4;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelPipeline;
import java.util.List;
import java.util.logging.Level;
import org.checkerframework.checker.nullness.qual.Nullable;

/**
 * Bridges the login compression handshake between 26.3 servers and 26.4 clients.
 * <p>
 * A 26.3 server turns compression on right after sending the compression packet, so its login finished packet is
 * compressed and it expects the client's login acknowledgement to be compressed as well. A 26.4 client only stores the
 * threshold from that packet and turns compression on when the login finished packet says so: it reads that packet
 * uncompressed and sends its acknowledgement uncompressed, compressing everything after it.
 * <p>
 * Between the login finished packet and the acknowledgement, the server's compression handlers are therefore taken out
 * of the pipeline and put back afterwards. Platforms with different handler names override the name methods.
 */
public class CompressionHandlerProvider implements Provider {

    public String compressorName() {
        return "compress";
    }

    public String decompressorName() {
        return "decompress";
    }

    /**
     * Takes the compression handlers out of the pipeline. Must be called on the channel's event loop.
     *
     * @param connection user connection
     * @param storables  protocol storables to keep the handlers in
     * @return whether the handlers were found and removed
     */
    public boolean pauseCompression(final UserConnection connection, final ProtocolStorables26_4 storables) {
        final Channel channel = connection.getChannel();
        if (channel == null) {
            return false;
        }

        final ChannelPipeline pipeline = channel.pipeline();
        final String compressorName = compressorName();
        final String decompressorName = decompressorName();
        final String compressorAnchor = previousName(pipeline, compressorName);
        final String decompressorAnchor = previousName(pipeline, decompressorName);
        if (compressorAnchor == null || decompressorAnchor == null) {
            Via.getPlatform().getLogger().warning("Could not find the compression handlers (" + compressorName + ", " + decompressorName
                + ") in the pipeline " + pipeline.names() + "; the 26.4 client will likely fail to log in");
            return false;
        }

        final ChannelHandler compressor = pipeline.remove(compressorName);
        final ChannelHandler decompressor = pipeline.remove(decompressorName);
        storables.setPausedCompression(new ProtocolStorables26_4.PausedCompression(
            compressor, compressorName, compressorAnchor, decompressor, decompressorName, decompressorAnchor));
        return true;
    }

    /**
     * Puts the compression handlers back where they were. Must be called on the channel's event loop.
     *
     * @param connection user connection
     * @param storables  protocol storables holding the handlers
     */
    public void resumeCompression(final UserConnection connection, final ProtocolStorables26_4 storables) {
        final ProtocolStorables26_4.PausedCompression paused = storables.pausedCompression();
        if (paused == null) {
            return;
        }

        storables.setPausedCompression(null);
        final Channel channel = connection.getChannel();
        if (channel == null) {
            return;
        }

        final ChannelPipeline pipeline = channel.pipeline();
        try {
            if (pipeline.get(paused.decompressorName()) == null) {
                pipeline.addAfter(paused.decompressorAnchor(), paused.decompressorName(), paused.decompressor());
            }
            if (pipeline.get(paused.compressorName()) == null) {
                pipeline.addAfter(paused.compressorAnchor(), paused.compressorName(), paused.compressor());
            }
        } catch (final RuntimeException e) {
            Via.getPlatform().getLogger().log(Level.SEVERE, "Failed to restore the compression handlers in " + pipeline.names(), e);
            channel.close();
        }
    }

    private static @Nullable String previousName(final ChannelPipeline pipeline, final String name) {
        final List<String> names = pipeline.names();
        final int index = names.indexOf(name);
        return index > 0 ? names.get(index - 1) : null;
    }
}
