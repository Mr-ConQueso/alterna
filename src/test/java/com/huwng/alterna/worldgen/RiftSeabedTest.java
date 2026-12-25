package com.huwng.alterna.worldgen;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RiftSeabedTest {
    @Test
    void matchesOriginalBasinOverAllCapDepths() {
        // Reference from ac3f14f's unoptimized inner loop. Water = 0, stone = 1, sand = 2.
        var rng = new java.util.Random(12415L);
        long hash = 1;
        for (int i = 0; i < 2048; i++) {
            int x = rng.nextInt(-8192, 8192), z = rng.nextInt(-8192, 8192);
            long seed = rng.nextLong();
            int cap = rng.nextInt(-664, -650);
            var column = new RiftSeabed(x, z, seed, cap);
            for (int y = cap + 1; y <= -350; y++) {
                double radial = rng.nextDouble(1.7);
                int material = column.material(y, radial, radial <= 1).ordinal();
                if (y > RiftSeabed.HIGHEST_SOLID_Y) assertEquals(0, material);
                hash = hash * 31 + material;
            }
        }
        assertEquals(-2314291646040925241L, hash);
    }
}
