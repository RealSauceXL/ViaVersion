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
package com.viaversion.viaversion.protocols.v26_3to26_4.data;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.data.MappingDataBase;
import com.viaversion.viaversion.api.data.MappingDataLoader;
import com.viaversion.viaversion.api.data.Mappings;

public final class MappingData26_4 extends MappingDataBase {

    private CompoundTag registryAdditions;
    private Mappings fluidMappings;
    private int intentionallyEmptySoundId = -1;

    public MappingData26_4() {
        super("26.3", "26.4");
    }

    @Override
    protected void loadExtras(final CompoundTag data) {
        // The flowing fluid variants were merged into their source fluids
        fluidMappings = loadMappings(data, "fluids");
        // Generated from the 26.4 server's data: block_sound_set and dispense_behavior in full, block_transformer/honeycomb and jukebox_song/flurry
        registryAdditions = MappingDataLoader.INSTANCE.loadNBTFromFile("registry-additions-26.4.nbt");
        intentionallyEmptySoundId = getFullSoundMappings() != null ? getFullSoundMappings().id("intentionally_empty") : -1;
    }

    public int getNewFluidId(final int id) {
        return fluidMappings.getNewId(id);
    }

    public CompoundTag registryAdditions(final String registry) {
        return registryAdditions.getCompoundTag(registry);
    }

    /**
     * Returns the 26.3 id of the removed intentionally_empty sound, which 26.4 replaced with absent optional sounds.
     *
     * @return 26.3 sound id, or -1
     */
    public int intentionallyEmptySoundId() {
        return intentionallyEmptySoundId;
    }
}
