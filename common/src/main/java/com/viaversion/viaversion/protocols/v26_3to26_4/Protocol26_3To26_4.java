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
package com.viaversion.viaversion.protocols.v26_3to26_4;

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.RegistryType;
import com.viaversion.viaversion.api.minecraft.TagData;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.data.version.StructuredDataKeys26_3;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.types.EntityDataTypes26_3;
import com.viaversion.viaversion.api.minecraft.Particle;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.SoundEvent;
import com.viaversion.viaversion.api.platform.providers.ViaProviders;
import com.viaversion.viaversion.api.protocol.AbstractProtocol;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.packet.provider.PacketTypesProvider;
import com.viaversion.viaversion.api.protocol.packet.provider.SimplePacketTypesProvider;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.misc.ParticleType;
import com.viaversion.viaversion.api.type.types.version.Types1_20_5;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.api.minecraft.Vector3d;
import com.viaversion.viaversion.connection.ProtocolStorablesBase;
import com.viaversion.viaversion.protocols.base.ClientboundLoginPackets;
import com.viaversion.viaversion.protocols.base.ServerboundLoginPackets;
import com.viaversion.viaversion.protocols.v1_21_7to1_21_9.packet.ServerboundConfigurationPackets1_21_9;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundConfigurationPackets26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.rewriter.RecipeDisplayRewriter26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.data.MappingData26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundConfigurationPackets26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPacket26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.provider.CompressionHandlerProvider;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.BlockItemPacketRewriter26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.BlockPacketRewriter26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.CommandRewriter26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.EntityPacketRewriter26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.storage.ProtocolStorables26_4;
import com.viaversion.viaversion.rewriter.IdRewriteFunction;
import com.viaversion.viaversion.rewriter.ParticleRewriter;
import com.viaversion.viaversion.rewriter.RecipeDisplayRewriter;
import com.viaversion.viaversion.rewriter.RegistryDataRewriter;
import com.viaversion.viaversion.rewriter.TagRewriter;
import com.viaversion.viaversion.rewriter.text.NBTComponentRewriter;
import com.viaversion.viaversion.util.ComponentUtil;
import com.viaversion.viaversion.util.Key;
import java.util.ArrayList;
import java.util.List;
import org.checkerframework.checker.nullness.qual.Nullable;

import static com.viaversion.viaversion.util.ProtocolUtil.packetTypeMap;

public final class Protocol26_3To26_4 extends AbstractProtocol<ClientboundPacket26_3, ClientboundPacket26_4, ServerboundPacket26_3, ServerboundPacket26_3> {

    public static final MappingData26_4 MAPPINGS = new MappingData26_4();
    private static final byte COMPRESSION_OPTION = 2;
    private static final float CURRENT_DOWN_RADIUS = 0.6F;
    private static final float BUBBLE_COLUMN_UP_POP_CHANCE = 0;
    private final EntityPacketRewriter26_4 entityRewriter = new EntityPacketRewriter26_4(this);
    private final BlockItemPacketRewriter26_4 itemRewriter = new BlockItemPacketRewriter26_4(this);
    private final BlockPacketRewriter26_4 blockRewriter = new BlockPacketRewriter26_4(this);
    private final ParticleRewriter<ClientboundPacket26_3> particleRewriter = new ParticleRewriter<>(this) {
        @Override
        public void rewriteParticle(final UserConnection connection, final Particle particle) {
            super.rewriteParticle(connection, particle);
            // Both gained data in 26.4, 26.3 clients had these values hardcoded
            if (currentDownId != -1 && particle.id() == currentDownId) {
                particle.add(Types.FLOAT, CURRENT_DOWN_RADIUS);
            } else if (bubbleColumnUpId != -1 && particle.id() == bubbleColumnUpId) {
                particle.add(Types.FLOAT, BUBBLE_COLUMN_UP_POP_CHANCE);
            }
        }
    };
    private final TagRewriter<ClientboundPacket26_3> tagRewriter = new TagRewriter26_4();
    private final NBTComponentRewriter<ClientboundPacket26_3> componentRewriter = new NBTComponentRewriter<>(this);
    private final RecipeDisplayRewriter<ClientboundPacket26_3> recipeRewriter = new RecipeDisplayRewriter26_3<>(this);
    private final RegistryDataRewriter registryDataRewriter = new RegistryDataRewriter(this);
    private int currentDownId = -1;
    private int bubbleColumnUpId = -1;

    public Protocol26_3To26_4() {
        super(ClientboundPacket26_3.class, ClientboundPacket26_4.class, ServerboundPacket26_3.class, ServerboundPacket26_3.class);
    }

    @Override
    protected void registerPackets() {
        super.registerPackets();
        registerLogin();

        blockRewriter.registerChunksBiomes();
        replaceClientbound(ClientboundPackets26_3.COMMANDS, new CommandRewriter26_4(this)::handle1_19);
        replaceClientbound(ClientboundPackets26_3.EXPLODE, this::handleExplode);

        // Transfers can carry properties now
        registerClientbound(ClientboundPackets26_3.TRANSFER, this::appendTransferProperties);
        registerClientbound(ClientboundConfigurationPackets26_3.TRANSFER, this::appendTransferProperties);
    }

    private void registerLogin() {
        // 26.4 replaced the RSA encryption request with an XDH key exchange whose session hash the 26.3 server can't verify
        registerClientbound(State.LOGIN, ClientboundLoginPackets.HELLO, wrapper -> {
            wrapper.cancel();
            final UserConnection connection = wrapper.user();
            final PacketWrapper disconnect = PacketWrapper.create(ClientboundLoginPackets.LOGIN_DISCONNECT, connection);
            disconnect.write(Types.COMPONENT, ComponentUtil.plainToJson("This server uses online mode and only supports Minecraft 26.4 through an offline-mode backend behind a proxy. Please join with 26.3 or older."));
            disconnect.sendFutureRaw().addListener(future -> connection.getChannel().close());
            Via.getPlatform().getLogger().warning("Disconnected 26.4 client " + connection.getChannel().remoteAddress()
                + ": online-mode encryption can't be translated for 26.4 clients");
        });

        registerClientbound(State.LOGIN, ClientboundLoginPackets.LOGIN_FINISHED, wrapper -> {
            wrapper.passthroughAll(); // Profile and session id
            final UserConnection connection = wrapper.user();
            if (!connection.getProtocolInfo().compressionEnabled()) {
                wrapper.write(Types.BYTE, (byte) 0);
                return;
            }

            // The 26.3 server already compresses this packet; the 26.4 client reads it uncompressed and turns compression on after it.
            // Send it raw, and get the uncompressed acknowledgement through, see CompressionHandlerProvider
            wrapper.write(Types.BYTE, COMPRESSION_OPTION);
            final ProtocolStorables26_4 storables = connection.storables(this);
            final CompressionHandlerProvider provider = Via.getManager().getProviders().get(CompressionHandlerProvider.class);
            provider.pauseCompression(connection, storables);
        });
        registerServerbound(State.LOGIN, ServerboundLoginPackets.LOGIN_ACKNOWLEDGED, wrapper -> {
            final UserConnection connection = wrapper.user();
            final ProtocolStorables26_4 storables = connection.storables(this);
            final CompressionHandlerProvider provider = Via.getManager().getProviders().get(CompressionHandlerProvider.class);
            provider.resumeCompression(connection, storables);
        });
        registerServerbound(State.LOGIN, ServerboundLoginPackets.OPTIONS_APPLIED, PacketWrapper::cancel); // Never requested
    }

    private void appendTransferProperties(final PacketWrapper wrapper) {
        wrapper.passthrough(Types.STRING); // Host
        wrapper.passthrough(Types.VAR_INT); // Port
        wrapper.write(Types.VAR_INT, 0); // Properties
    }

    private void handleExplode(final PacketWrapper wrapper) {
        wrapper.passthrough(Types.DOUBLE); // X
        wrapper.passthrough(Types.DOUBLE); // Y
        wrapper.passthrough(Types.DOUBLE); // Z
        wrapper.passthrough(Types.FLOAT); // Radius
        wrapper.passthrough(Types.INT); // Block count

        // Player knockback is sent as a separate packet now
        Vector3d knockback = null;
        if (wrapper.read(Types.BOOLEAN)) {
            knockback = new Vector3d(wrapper.read(Types.DOUBLE), wrapper.read(Types.DOUBLE), wrapper.read(Types.DOUBLE));
        }

        wrapper.write(Types.BOOLEAN, true); // Explosion particle present
        particleRewriter.passthroughParticle(wrapper);

        // Read the sound now, but write it once we know whether it should be played (last field in 26.3)
        Holder<SoundEvent> sound = wrapper.read(Types.SOUND_EVENT);
        if (sound.hasId()) {
            final int mappedId = MAPPINGS.getSoundMappings().getNewId(sound.id());
            sound = mappedId != -1 ? Holder.of(mappedId) : null;
        }

        final List<Object[]> blockParticles = new ArrayList<>();
        final int blockParticleCount = wrapper.read(Types.VAR_INT);
        for (int i = 0; i < blockParticleCount; i++) {
            final Particle particle = wrapper.read(particleRewriter.particleType());
            particleRewriter.rewriteParticle(wrapper.user(), particle);
            blockParticles.add(new Object[]{particle, wrapper.read(Types.FLOAT), wrapper.read(Types.FLOAT), wrapper.read(Types.VAR_INT)});
        }

        final boolean playSound = wrapper.read(Types.BOOLEAN);
        wrapper.write(Types.OPTIONAL_SOUND_EVENT, playSound ? sound : null);
        wrapper.write(Types.VAR_INT, blockParticleCount);
        for (final Object[] blockParticle : blockParticles) {
            wrapper.write(particleRewriter.mappedParticleType(), (Particle) blockParticle[0]);
            wrapper.write(Types.FLOAT, (Float) blockParticle[1]); // Scaling
            wrapper.write(Types.FLOAT, (Float) blockParticle[2]); // Speed
            wrapper.write(Types.VAR_INT, (Integer) blockParticle[3]); // Weight
        }

        if (knockback != null) {
            final PacketWrapper motion = wrapper.create(ClientboundPackets26_4.ADD_ENTITY_MOTION);
            motion.write(Types.VAR_INT, entityRewriter.tracker(wrapper.user()).clientEntityId());
            motion.write(Types.LOW_PRECISION_VECTOR, knockback);
            motion.scheduleSend(Protocol26_3To26_4.class);
        }
    }

    @Override
    protected void onMappingDataLoaded() {
        EntityTypes26_4.initialize(this);
        ParticleType.Fillers.fill26_4(this);
        mappedTypes().structuredData.filler(this).add(StructuredDataKey.CUSTOM_DATA, StructuredDataKey.MAX_STACK_SIZE, StructuredDataKey.MAX_DAMAGE,
            StructuredDataKey.UNBREAKABLE1_21_5, StructuredDataKey.RARITY, StructuredDataKey.TOOLTIP_DISPLAY26_4, StructuredDataKey.DAMAGE_RESISTANT26_1,
            StructuredDataKey.CUSTOM_NAME, StructuredDataKey.LORE, StructuredDataKey.ENCHANTMENTS1_21_5,
            StructuredDataKey.CUSTOM_MODEL_DATA1_21_4, StructuredDataKey.BLOCKS_ATTACKS26_1, StructuredDataKey.PROVIDES_BANNER_PATTERNS26_1,
            StructuredDataKey.REPAIR_COST, StructuredDataKey.CREATIVE_SLOT_LOCK, StructuredDataKey.ENCHANTMENT_GLINT_OVERRIDE,
            StructuredDataKey.INTANGIBLE_PROJECTILE, StructuredDataKey.STORED_ENCHANTMENTS1_21_5, StructuredDataKey.DYED_COLOR1_21_5,
            StructuredDataKey.MAP_ID, StructuredDataKey.MAP_DECORATIONS, StructuredDataKey.MAP_POST_PROCESSING,
            StructuredDataKey.POTION_CONTENTS1_21_2, StructuredDataKey.SUSPICIOUS_STEW_EFFECTS, StructuredDataKey.WRITABLE_BOOK_CONTENT,
            StructuredDataKey.WRITTEN_BOOK_CONTENT, StructuredDataKey.TRIM26_3, StructuredDataKey.DEBUG_STICK_STATE, StructuredDataKey.ENTITY_DATA1_21_9,
            StructuredDataKey.BUCKET_ENTITY_DATA, StructuredDataKey.BLOCK_ENTITY_DATA1_21_9, StructuredDataKey.INSTRUMENT26_3,
            StructuredDataKey.RECIPES, StructuredDataKey.LODESTONE_TRACKER, StructuredDataKey.FIREWORK_EXPLOSION, StructuredDataKey.FIREWORKS,
            StructuredDataKey.PROFILE1_21_9, StructuredDataKey.NOTE_BLOCK_SOUND, StructuredDataKey.BANNER_PATTERNS, StructuredDataKey.BASE_COLOR,
            StructuredDataKey.BLOCK_STATE, StructuredDataKey.BEES1_21_9, StructuredDataKey.LOCK1_21_2,
            StructuredDataKey.CONTAINER_LOOT, StructuredDataKey.TOOL1_21_5, StructuredDataKey.ITEM_NAME, StructuredDataKey.OMINOUS_BOTTLE_AMPLIFIER,
            StructuredDataKey.FOOD1_21_2, StructuredDataKey.JUKEBOX_PLAYABLE26_1, StructuredDataKey.ATTRIBUTE_MODIFIERS1_21_6,
            StructuredDataKey.REPAIRABLE, StructuredDataKey.ENCHANTABLE, StructuredDataKey.CONSUMABLE26_4, StructuredDataKey.ATTACK_RANGE,
            StructuredDataKey.USE_COOLDOWN, StructuredDataKey.DAMAGE, StructuredDataKey.EQUIPPABLE26_4, StructuredDataKey.ITEM_MODEL,
            StructuredDataKey.GLIDER, StructuredDataKey.TOOLTIP_STYLE, StructuredDataKey.DEATH_PROTECTION26_3, StructuredDataKey.WEAPON,
            StructuredDataKey.POTION_DURATION_SCALE, StructuredDataKey.VILLAGER_VARIANT, StructuredDataKey.WOLF_VARIANT, StructuredDataKey.WOLF_COLLAR,
            StructuredDataKey.FOX_VARIANT, StructuredDataKey.SALMON_SIZE, StructuredDataKey.PARROT_VARIANT, StructuredDataKey.TROPICAL_FISH_PATTERN,
            StructuredDataKey.TROPICAL_FISH_BASE_COLOR, StructuredDataKey.TROPICAL_FISH_PATTERN_COLOR, StructuredDataKey.MOOSHROOM_VARIANT,
            StructuredDataKey.RABBIT_VARIANT, StructuredDataKey.PIG_VARIANT, StructuredDataKey.FROG_VARIANT, StructuredDataKey.HORSE_VARIANT,
            StructuredDataKey.PAINTING_VARIANT, StructuredDataKey.LLAMA_VARIANT, StructuredDataKey.AXOLOTL_VARIANT, StructuredDataKey.CAT_VARIANT,
            StructuredDataKey.CAT_COLLAR, StructuredDataKey.SHEEP_COLOR, StructuredDataKey.SHULKER_COLOR, StructuredDataKey.PROVIDES_TRIM_MATERIAL26_3,
            StructuredDataKey.BREAK_SOUND, StructuredDataKey.COW_VARIANT, StructuredDataKey.CHICKEN_VARIANT26_1, StructuredDataKey.WOLF_SOUND_VARIANT,
            StructuredDataKey.USE_EFFECTS, StructuredDataKey.MINIMUM_ATTACK_CHARGE, StructuredDataKey.DAMAGE_TYPE26_1, StructuredDataKey.PIERCING_WEAPON,
            StructuredDataKey.KINETIC_WEAPON, StructuredDataKey.ZOMBIE_NAUTILUS_VARIANT26_1, StructuredDataKey.ADDITIONAL_TRADE_COST,
            StructuredDataKey.DYE, StructuredDataKey.PIG_SOUND_VARIANT, StructuredDataKey.COW_SOUND_VARIANT, StructuredDataKey.CHICKEN_SOUND_VARIANT, StructuredDataKey.CAT_SOUND_VARIANT,
            StructuredDataKey.PROVIDES_POTTERY_PATTERN, StructuredDataKey.BLOCK_TRANSFORMER, StructuredDataKey.COMPOSTABLE, StructuredDataKey.VILLAGER_FOOD,
            StructuredDataKey.COOKING_FUEL, StructuredDataKey.BREWING_FUEL, StructuredDataKey.MOB_VISIBILITY, StructuredDataKey.SIGN_TEXT_BACK, StructuredDataKey.SIGN_TEXT_FRONT,
            StructuredDataKey.WAXED, StructuredDataKey.CUSHION_COLOR, StructuredDataKey.ATTACK_ANIMATION, StructuredDataKey.INTERACT_ANIMATION);

        currentDownId = MAPPINGS.getParticleMappings().mappedId("current_down");
        bubbleColumnUpId = MAPPINGS.getParticleMappings().mappedId("bubble_column_up");

        tagRewriter.renameTag(RegistryType.ENTITY, "freeze_immune_entity_types", "immune_to_freezing");

        // New synchronized registries, and entries the client's built-in data refers to
        for (final String registry : new String[]{"block_sound_set", "dispense_behavior", "block_transformer", "jukebox_song"}) {
            registryDataRewriter.addEntries(registry, registryDataRewriter.entriesFromTag(MAPPINGS.registryAdditions(registry)));
        }

        super.onMappingDataLoaded();
    }

    @Override
    public void register(final ViaProviders providers) {
        providers.register(CompressionHandlerProvider.class, new CompressionHandlerProvider());
    }

    @Override
    public ProtocolStorablesBase createStorables() {
        return new ProtocolStorables26_4();
    }

    @Override
    public void init(final UserConnection connection) {
        addEntityTracker(connection);
        addItemHasher(connection);
    }

    @Override
    public MappingData26_4 getMappingData() {
        return MAPPINGS;
    }

    @Override
    public EntityPacketRewriter26_4 getEntityRewriter() {
        return entityRewriter;
    }

    @Override
    public BlockItemPacketRewriter26_4 getItemRewriter() {
        return itemRewriter;
    }

    @Override
    public BlockPacketRewriter26_4 getBlockRewriter() {
        return blockRewriter;
    }

    @Override
    public RegistryDataRewriter getRegistryDataRewriter() {
        return registryDataRewriter;
    }

    @Override
    public RecipeDisplayRewriter<ClientboundPacket26_3> getRecipeRewriter() {
        return recipeRewriter;
    }

    @Override
    public ParticleRewriter<ClientboundPacket26_3> getParticleRewriter() {
        return particleRewriter;
    }

    @Override
    public TagRewriter<ClientboundPacket26_3> getTagRewriter() {
        return tagRewriter;
    }

    @Override
    public NBTComponentRewriter<ClientboundPacket26_3> getComponentRewriter() {
        return componentRewriter;
    }

    @Override
    public Types1_20_5<StructuredDataKeys26_3, EntityDataTypes26_3> types() {
        return VersionedTypes.V26_3;
    }

    @Override
    public Types1_20_5<StructuredDataKeys26_3, EntityDataTypes26_3> mappedTypes() {
        return VersionedTypes.V26_4;
    }

    @Override
    protected PacketTypesProvider<ClientboundPacket26_3, ClientboundPacket26_4, ServerboundPacket26_3, ServerboundPacket26_3> createPacketTypesProvider() {
        return new SimplePacketTypesProvider<>(
            packetTypeMap(unmappedClientboundPacketType, ClientboundPackets26_3.class, ClientboundConfigurationPackets26_3.class),
            packetTypeMap(mappedClientboundPacketType, ClientboundPackets26_4.class, ClientboundConfigurationPackets26_4.class),
            packetTypeMap(mappedServerboundPacketType, ServerboundPackets26_3.class, ServerboundConfigurationPackets1_21_9.class),
            packetTypeMap(unmappedServerboundPacketType, ServerboundPackets26_3.class, ServerboundConfigurationPackets1_21_9.class)
        );
    }

    private final class TagRewriter26_4 extends TagRewriter<ClientboundPacket26_3> {

        private TagRewriter26_4() {
            super(Protocol26_3To26_4.this);
        }

        @Override
        public @Nullable IdRewriteFunction getRewriter(final RegistryType tagType) {
            if (tagType == RegistryType.FLUID) {
                return MAPPINGS::getNewFluidId;
            }
            return super.getRewriter(tagType);
        }

        @Override
        public void handle(final PacketWrapper wrapper, final RegistryType registryType) {
            if (registryType != RegistryType.ENTITY) {
                super.handle(wrapper, registryType);
                return;
            }

            // ignores_poison_and_regen was split into immune_to_poison and immune_to_regeneration
            final int size = wrapper.read(Types.VAR_INT);
            final List<TagData> tags = new ArrayList<>(size + 1);
            for (int i = 0; i < size; i++) {
                final String identifier = wrapper.read(Types.STRING);
                final int[] entries = wrapper.read(Types.VAR_INT_ARRAY_PRIMITIVE);
                if (Key.stripMinecraftNamespace(identifier).equals("ignores_poison_and_regen")) {
                    tags.add(new TagData("minecraft:immune_to_poison", entries));
                    tags.add(new TagData("minecraft:immune_to_regeneration", entries.clone()));
                } else {
                    tags.add(new TagData(identifier, entries));
                }
            }

            wrapper.write(Types.VAR_INT, tags.size());
            for (final TagData tag : tags) {
                wrapper.write(Types.STRING, tag.identifier());
                wrapper.write(Types.VAR_INT_ARRAY_PRIMITIVE, tag.entries());
            }
            wrapper.rewindReader(1 + tags.size() * 2);
            super.handle(wrapper, registryType);
        }
    }
}
