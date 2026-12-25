package com.huwng.alterna.worldgen;

import java.util.Random;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RiftOriginTest {
    // Independent copy of the pre-optimization cell seed and Java LCG draws.
    private static BlockPos reference(long seed, int x, int z) {
        long h = (seed * 341873128712L + x) * 132897987541L + z;
        h = (h ^ h >>> 33) * 0xff51afd7ed558ccdL;
        h = (h ^ h >>> 33) * 0xc4ceb9fe1a85ec53L;
        Random rng = new Random(h ^ h >>> 33);
        if (rng.nextDouble() > 0.30) return null;
        return new BlockPos((x * 240 + rng.nextInt(240)) * 16 + 8, 128,
                (z * 240 + rng.nextInt(240)) * 16 + 8);
    }

    @Test
    void matchesOriginalSeedAndDrawOrder() {
        Random cases = new Random(764);
        for (int i = 0; i < 10_000; i++) {
            long seed = cases.nextLong();
            int x = cases.nextInt(-7800, 7800), z = cases.nextInt(-7800, 7800);
            assertEquals(reference(seed, x, z), GiantCrackParams.originForCell(seed, x, z));
        }
    }

    @Test
    void negativeCellBoundariesAndKnownMapMarker() {
        for (int x : new int[]{-3841, -3840, -3839, -1, 0, 3839, 3840}) {
            for (long seed = -10; seed <= 10; seed++) {
                var pos = new BlockPos(x, 0, -x);
                assertEquals(reference(seed, Math.floorDiv(x, 3840), Math.floorDiv(-x, 3840)),
                        GiantCrackParams.findNearestCrack(seed, pos, 0));
            }
        }
        assertEquals(new BlockPos(2920, 128, -104), GiantCrackParams.findNearestCrack(0L, BlockPos.ZERO, 16));
    }
}
