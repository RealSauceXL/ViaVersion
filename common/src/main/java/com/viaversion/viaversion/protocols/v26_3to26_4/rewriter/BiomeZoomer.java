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

import com.viaversion.viaversion.api.minecraft.chunks.ChunkSection;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.minecraft.chunks.DataPaletteImpl;
import com.viaversion.viaversion.api.type.types.chunk.BiomePaletteType26_4;

/**
 * Turns the 4x4x4 noise biomes of a chunk column into the per-block biomes sent since 26.4, using the same zoom
 * a 26.3 client does when it looks up the biome at a block (BiomeManager#getBiome).
 * <p>
 * Neighbouring chunks are not known here, so cells beyond the column's edges are clamped to the column, and cells
 * above or below it to its top and bottom sections, as the client clamps them too.
 */
public final class BiomeZoomer {

    private static final int NOISE_CELLS = ChunkSection.BIOME_SIZE;

    private BiomeZoomer() {
    }

    /**
     * Zooms the noise biome palettes of a chunk column.
     *
     * @param noiseBiomes noise biome palette per section, bottom up
     * @param chunkX      chunk x
     * @param chunkZ      chunk z
     * @param minY        world min y
     * @param seed        hashed seed from the login or respawn packet
     * @return per-block biome palettes per section
     */
    public static DataPalette[] zoom(final DataPalette[] noiseBiomes, final int chunkX, final int chunkZ, final int minY, final long seed) {
        final int sections = noiseBiomes.length;
        final int[] noise = new int[sections * NOISE_CELLS];
        final boolean[] singleValue = new boolean[sections];
        for (int s = 0; s < sections; s++) {
            final DataPalette palette = noiseBiomes[s];
            singleValue[s] = palette.size() == 1;
            for (int i = 0; i < NOISE_CELLS; i++) {
                noise[s * NOISE_CELLS + i] = singleValue[s] ? palette.idByIndex(0) : palette.idAt(i);
            }
        }

        final int minQuartX = chunkX << 2;
        final int minQuartZ = chunkZ << 2;
        final int minQuartY = minY >> 2;
        final int maxQuartY = minQuartY + sections * 4 - 1;
        final DataPalette[] zoomed = new DataPalette[sections];
        for (int s = 0; s < sections; s++) {
            // Blocks only ever pick cells from this section and the ones next to it
            if (singleValue[s] && sameSingleValue(noise, singleValue, s, s - 1) && sameSingleValue(noise, singleValue, s, s + 1)) {
                final DataPaletteImpl palette = new DataPaletteImpl(BiomePaletteType26_4.SIZE, 1);
                palette.addId(noise[s * NOISE_CELLS]);
                zoomed[s] = palette;
                continue;
            }

            final DataPaletteImpl palette = new DataPaletteImpl(BiomePaletteType26_4.SIZE, 4);
            final int sectionMinY = minY + (s << 4);
            for (int y = 0; y < 16; y++) {
                final int absY = sectionMinY + y - 2;
                final int parentY = absY >> 2;
                final double fractY = (absY & 3) / 4.0;
                for (int z = 0; z < 16; z++) {
                    final int absZ = (chunkZ << 4) + z - 2;
                    final int parentZ = absZ >> 2;
                    final double fractZ = (absZ & 3) / 4.0;
                    for (int x = 0; x < 16; x++) {
                        final int absX = (chunkX << 4) + x - 2;
                        final int parentX = absX >> 2;
                        final double fractX = (absX & 3) / 4.0;

                        // Skip the distance math if all candidate cells hold the same biome
                        final int first = noiseBiome(noise, parentX, parentY, parentZ, minQuartX, minQuartZ, minQuartY, maxQuartY);
                        boolean uniform = true;
                        for (int i = 1; i < 8 && uniform; i++) {
                            uniform = noiseBiome(noise, cornerX(i, parentX), cornerY(i, parentY), cornerZ(i, parentZ), minQuartX, minQuartZ, minQuartY, maxQuartY) == first;
                        }

                        final int biome;
                        if (uniform) {
                            biome = first;
                        } else {
                            int minI = 0;
                            double minFiddledDistance = Double.POSITIVE_INFINITY;
                            for (int i = 0; i < 8; i++) {
                                final boolean xEven = (i & 4) == 0;
                                final boolean yEven = (i & 2) == 0;
                                final boolean zEven = (i & 1) == 0;
                                final double distanceX = xEven ? fractX : fractX - 1.0;
                                final double distanceY = yEven ? fractY : fractY - 1.0;
                                final double distanceZ = zEven ? fractZ : fractZ - 1.0;
                                final double next = fiddledDistance(seed, cornerX(i, parentX), cornerY(i, parentY), cornerZ(i, parentZ), distanceX, distanceY, distanceZ);
                                if (minFiddledDistance > next) {
                                    minI = i;
                                    minFiddledDistance = next;
                                }
                            }
                            biome = noiseBiome(noise, cornerX(minI, parentX), cornerY(minI, parentY), cornerZ(minI, parentZ), minQuartX, minQuartZ, minQuartY, maxQuartY);
                        }
                        palette.setIdAt(palette.index(x, y, z), biome);
                    }
                }
            }
            zoomed[s] = palette;
        }
        return zoomed;
    }

    private static boolean sameSingleValue(final int[] noise, final boolean[] singleValue, final int section, final int otherSection) {
        if (otherSection < 0 || otherSection >= singleValue.length) {
            return true; // Clamped to the section itself
        }
        return singleValue[otherSection] && noise[otherSection * NOISE_CELLS] == noise[section * NOISE_CELLS];
    }

    private static int cornerX(final int i, final int parentX) {
        return (i & 4) == 0 ? parentX : parentX + 1;
    }

    private static int cornerY(final int i, final int parentY) {
        return (i & 2) == 0 ? parentY : parentY + 1;
    }

    private static int cornerZ(final int i, final int parentZ) {
        return (i & 1) == 0 ? parentZ : parentZ + 1;
    }

    private static int noiseBiome(final int[] noise, final int quartX, final int quartY, final int quartZ,
                                  final int minQuartX, final int minQuartZ, final int minQuartY, final int maxQuartY) {
        final int x = clamp(quartX, minQuartX, minQuartX + 3) - minQuartX;
        final int z = clamp(quartZ, minQuartZ, minQuartZ + 3) - minQuartZ;
        final int y = clamp(quartY, minQuartY, maxQuartY) - minQuartY;
        // Section index, then (y << 2 | z) << 2 | x within the section
        return noise[(y >> 2) * NOISE_CELLS + (((y & 3) << 2 | z) << 2 | x)];
    }

    private static int clamp(final int value, final int min, final int max) {
        return value < min ? min : Math.min(value, max);
    }

    private static double fiddledDistance(final long seed, final int x, final int y, final int z,
                                          final double distanceX, final double distanceY, final double distanceZ) {
        long rval = next(seed, x);
        rval = next(rval, y);
        rval = next(rval, z);
        rval = next(rval, x);
        rval = next(rval, y);
        rval = next(rval, z);
        final double fiddleX = fiddle(rval);
        rval = next(rval, seed);
        final double fiddleY = fiddle(rval);
        rval = next(rval, seed);
        final double fiddleZ = fiddle(rval);
        return square(distanceZ + fiddleZ) + square(distanceY + fiddleY) + square(distanceX + fiddleX);
    }

    private static long next(long rval, final long c) {
        rval *= rval * 6364136223846793005L + 1442695040888963407L;
        return rval + c;
    }

    private static double fiddle(final long rval) {
        final double uniform = Math.floorMod(rval >> 24, 1024) / 1024.0;
        return (uniform - 0.5) * 0.9;
    }

    private static double square(final double value) {
        return value * value;
    }
}
