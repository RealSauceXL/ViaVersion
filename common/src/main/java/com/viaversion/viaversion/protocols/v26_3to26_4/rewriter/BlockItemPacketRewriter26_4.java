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

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.SoundEvent;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.data.Equippable;
import com.viaversion.viaversion.api.minecraft.item.data.consumable.Consumable1_21_2;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.rewriter.StructuredItemRewriter;
import org.checkerframework.checker.nullness.qual.Nullable;

public final class BlockItemPacketRewriter26_4 extends StructuredItemRewriter<ClientboundPacket26_3, ServerboundPacket26_3, Protocol26_3To26_4> {

    // Sounds without a 26.4 id (only intentionally_empty) are turned into this placeholder by the generic holder rewriting
    private static final String UNKNOWN_SOUND = "viaversion:unknown";

    public BlockItemPacketRewriter26_4(final Protocol26_3To26_4 protocol) {
        super(protocol);
    }

    @Override
    protected void registerPackets() {
    }

    @Override
    protected void handleItemDataComponentsToClient(final UserConnection connection, final Item item, final StructuredDataContainer container) {
        upgradeData(container);
        super.handleItemDataComponentsToClient(connection, item, container);
    }

    @Override
    protected void handleItemDataComponentsToServer(final UserConnection connection, final Item item, final StructuredDataContainer container) {
        downgradeData(container, Protocol26_3To26_4.MAPPINGS.intentionallyEmptySoundId());
        super.handleItemDataComponentsToServer(connection, item, container);
    }

    // Called after the sound ids have been mapped to 26.4
    public static void upgradeData(final StructuredDataContainer container) {
        container.replaceKey(StructuredDataKey.TOOLTIP_DISPLAY, StructuredDataKey.TOOLTIP_DISPLAY26_4);
        container.replace(StructuredDataKey.CONSUMABLE26_3, StructuredDataKey.CONSUMABLE26_4, consumable -> {
            final Holder<SoundEvent> sound = upgradeSound(consumable.sound());
            return sound == consumable.sound() ? consumable
                : new Consumable1_21_2(consumable.consumeSeconds(), consumable.animationType(), sound, consumable.hasConsumeParticles(), consumable.consumeEffects());
        });
        container.replace(StructuredDataKey.EQUIPPABLE1_21_6, StructuredDataKey.EQUIPPABLE26_4, equippable -> withSounds(equippable,
            upgradeSound(equippable.soundEvent()), upgradeSound(equippable.shearingSound())));
    }

    // Called after the sound ids have been mapped back to 26.3
    public static void downgradeData(final StructuredDataContainer container, final int intentionallyEmptySoundId) {
        container.replaceKey(StructuredDataKey.TOOLTIP_DISPLAY26_4, StructuredDataKey.TOOLTIP_DISPLAY);
        container.replace(StructuredDataKey.CONSUMABLE26_4, StructuredDataKey.CONSUMABLE26_3, consumable -> {
            if (consumable.sound() != null) {
                return consumable;
            }
            return new Consumable1_21_2(consumable.consumeSeconds(), consumable.animationType(), emptySound(intentionallyEmptySoundId),
                consumable.hasConsumeParticles(), consumable.consumeEffects());
        });
        container.replace(StructuredDataKey.EQUIPPABLE26_4, StructuredDataKey.EQUIPPABLE1_21_6, equippable -> withSounds(equippable,
            equippable.soundEvent() != null ? equippable.soundEvent() : emptySound(intentionallyEmptySoundId),
            equippable.shearingSound() != null ? equippable.shearingSound() : emptySound(intentionallyEmptySoundId)));
    }

    private static @Nullable Holder<SoundEvent> upgradeSound(@Nullable final Holder<SoundEvent> sound) {
        if (sound != null && sound.isDirect() && sound.value().identifier().equals(UNKNOWN_SOUND)) {
            return null; // intentionally_empty is now just an absent sound
        }
        return sound;
    }

    private static Holder<SoundEvent> emptySound(final int intentionallyEmptySoundId) {
        return intentionallyEmptySoundId != -1 ? Holder.of(intentionallyEmptySoundId) : Holder.of(new SoundEvent("minecraft:intentionally_empty", null));
    }

    private static Equippable withSounds(final Equippable equippable, @Nullable final Holder<SoundEvent> sound, @Nullable final Holder<SoundEvent> shearingSound) {
        if (sound == equippable.soundEvent() && shearingSound == equippable.shearingSound()) {
            return equippable;
        }
        return new Equippable(equippable.equipmentSlot(), sound, equippable.model(), equippable.cameraOverlay(), equippable.allowedEntities(),
            equippable.dispensable(), equippable.swappable(), equippable.damageOnHurt(), equippable.equipOnInteract(), equippable.canBeSheared(), shearingSound);
    }
}
