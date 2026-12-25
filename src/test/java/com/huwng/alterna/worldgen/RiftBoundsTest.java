package com.huwng.alterna.worldgen;

import java.util.Arrays;
import java.util.Random;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RiftBoundsTest {
    @Test
    void transverseLimitIncludesRimAndDeepShell() {
        for (double width = 0.1; width < 100; width += 0.25) {
            double rim = width * 1.5 * 1.3 * 1.135 * Math.sqrt(1.5);
            assertTrue(GiantCrackParams.transverseLimit(width, 0, false) >= rim);
            for (double flare : new double[]{0, 0.1, 25, 70}) {
                double outer = width * 1.5 + flare;
                double shell = outer * (1.3 + 24 / Math.max(1.0, outer));
                assertTrue(GiantCrackParams.transverseLimit(width, flare, true) >= shell);
            }
        }
    }

    @Test
    void indexPreservesOrderAndIncludesEveryHit() {
        var random = new Random(331);
        for (int seed = 0; seed < 12; seed++) {
            var rng = RandomSource.create(seed);
            var ledges = RiftLedge.buildLedges(rng, 128, 820);
            var giants = RiftGiantLedge.buildGiantLedges(rng, 128, 820);
            var bridges = RiftBridge.buildBridges(rng, 128, 820, null);
            var index = new RiftDecorationIndex(128, 820, ledges, giants, bridges);
            for (int y = -339; y <= 128; y++) {
                var slice = index.at(y);
                assertOrdered(ledges, slice.ledges());
                assertOrdered(giants, slice.giants());
                assertOrdered(bridges, slice.bridges());
                for (int i = 0; i < 10; i++) {
                    double a = random.nextDouble(-180, 180), b = random.nextDouble(-70, 70);
                    boolean vine = false;
                    for (var ledge : ledges) {
                        if (RiftLedge.isInsideLedge(ledge, a, b, i, y, seed, 180, 32, seed)) {
                            assertTrue(Arrays.asList(slice.ledges()).contains(ledge));
                            vine = true;
                        }
                    }
                    for (var giant : giants) {
                        if (y <= -100 && RiftGiantLedge.isInsideGiantLedge(giant, a, b, i, y, seed, 180, 32, seed)) {
                            assertTrue(Arrays.asList(slice.giants()).contains(giant));
                            vine = true;
                        }
                    }
                    for (var bridge : bridges) {
                        if (RiftBridge.isInsideBridge(bridge, a, b, i, y, seed, 180, 32, seed)) {
                            assertTrue(Arrays.asList(slice.bridges()).contains(bridge));
                        }
                    }
                    if (vine) assertTrue(slice.reachesVines(a + 10.61, b - 10.61, 180, 32, 11));
                }
            }
        }
    }

    private static <T> void assertOrdered(T[] original, T[] selected) {
        int previous = -1;
        for (T entry : selected) {
            int index = Arrays.asList(original).indexOf(entry);
            assertTrue(index > previous);
            previous = index;
        }
    }
}
