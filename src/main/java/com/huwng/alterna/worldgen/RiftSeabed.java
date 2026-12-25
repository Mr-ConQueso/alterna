package com.huwng.alterna.worldgen;

import java.util.ArrayList;

import static com.huwng.alterna.worldgen.GiantCrackParams.clamp;
import static com.huwng.alterna.worldgen.GiantCrackParams.hashNoise;
import static com.huwng.alterna.worldgen.GiantCrackParams.lerp;
import static com.huwng.alterna.worldgen.GiantCrackParams.smoothNoise3D;

/** Column samples are private to one segment and chunk, never shared between generation jobs. */
final class RiftSeabed {
    enum Material { WATER, STONE, SAND }

    // Highest plateau = -480 + 10 + 3.5 + 8.5. The other surface is at most
    // -651 + 18 + 14 + 8 + 3. A pillar adds <= 45 and an arch <= 18.6.
    static final int HIGHEST_SOLID_Y = -413;

    private final int x, z, capY;
    private final long seed;
    private final double plateau, seabed, cliff, ravineWidth, ravineDepth;
    private final boolean outcrop;
    private final int sandThickness;
    private final Pillar[] pillars;
    private final Arch[] arches;

    RiftSeabed(int x, int z, long seed, int capY) {
        this.x = x;
        this.z = z;
        this.seed = seed;
        this.capY = capY;
        ravineWidth = ravineWidth(x, z, seed);
        boolean ravine = ravineWidth >= 0;
        ravineDepth = ravine ? 60.0 + (noise(0x77E12A55L, 30) + 1.0) * 0.5 * 60.0 : 0.0;
        double outcropNoise = noise(0x07C120L, 14);
        outcrop = !ravine && outcropNoise > 0.28;
        double height = outcrop ? clamp((outcropNoise - 0.28) / 0.35, 0, 1)
                * (3.5 + (noise(0x07C121L, 5) + 1.0) * 2.5) : 0;
        plateau = -480.0 + noise(0x151A0D1L, 28) * 10.0 + noise(0x151A0D2L, 9) * 3.5 + height;
        cliff = clamp((noise(0xC11FF01L, 38) - 0.16) / 0.35, 0, 1);
        seabed = capY + 18.0 + noise(0x3344AAL, 36) * 14.0 + noise(0x5566BBL, 18) * 8.0
                + noise(0x7788CCL, 8) * 3.0;
        sandThickness = noise(0x5A4D5L, 6) > 0.1 ? 3 : 2;
        pillars = ravine ? NO_PILLARS : pillars(x, z, seed);
        arches = ravine ? NO_ARCHES : arches(x, z, seed);
    }

    private double noise(long salt, double scale) {
        return smoothNoise3D(x, 0, z, seed ^ salt, scale);
    }

    Material material(int y, double radial, boolean onIsland) {
        // The island radius drifts with Y. Only the X/Z coefficients above are reusable.
        double surface = seabed;
        if (onIsland) {
            double drop = cliff == 0 ? 0 : Math.pow(radial, 5.0) * 100.0 * cliff;
            double dome = radial * radial * 14.0 + drop;
            double blend = clamp((radial - 0.60) / 0.35, 0, 1);
            surface = lerp(plateau - dome, seabed, blend * blend * (3.0 - 2.0 * blend));
        }
        surface = Math.max(capY + 2.0, surface);
        if (ravineWidth >= 0) {
            double rough = smoothNoise3D(x, y, z, seed ^ 0x88F23B66L, 3.5) * 0.12;
            double width = ravineWidth + rough;
            if (y > surface - ravineDepth * Math.max(0, 1.0 - width * width)) return Material.WATER;
        }
        if (y >= surface - 6 && y <= surface + 19) {
            for (Arch arch : arches) {
                double top = surface + arch.peak;
                double bottom = top - arch.thickness;
                double rough = smoothNoise3D(x, y, z, arch.seed ^ 0x334455L, 2.5) * 0.6;
                if (y <= top + rough && y >= bottom - rough) return Material.STONE;
                if (y < bottom - rough && y >= surface) return Material.WATER;
            }
        }
        if (insidePillar(pillars, x, y, z, surface)) return Material.STONE;
        if (y > surface) return Material.WATER;
        boolean steep = radial > 0.65 && cliff > 0.3;
        return !outcrop && !steep && y >= surface - sandThickness + 0.001 ? Material.SAND : Material.STONE;
    }

    /** Negative outside a ravine. */
    static double ravineWidth(int x, int z, long seed) {
        double rWarpX = smoothNoise3D(x, 0, z, seed ^ 0x9A8B7C11L, 42.0) * 16.0;
        double rWarpZ = smoothNoise3D(x, 0, z, seed ^ 0x6E5D4C22L, 42.0) * 16.0;
        double ravNoise = Math.abs(smoothNoise3D(x + rWarpX, 0, z + rWarpZ, seed ^ 0x3B2A1933L, 48.0));
        double ravMask = smoothNoise3D(x, 0, z, seed ^ 0xFAEB0144L, 85.0);
        return ravMask > 0.02 && ravNoise < 0.085 ? ravNoise / 0.085 : -1;
    }

    static boolean blocksTree(int x, int z, long seed) {
        // Tree selection has already excluded ravines.
        return insidePillar(pillars(x, z, seed), x, -475, z, -480.0);
    }

    private static boolean insidePillar(Pillar[] pillars, int x, int y, int z, double surface) {
        if (y < surface - 12 || y > surface + 45) return false;
        for (Pillar pillar : pillars) {
            if (y > surface + pillar.height) continue;
            double fraction = Math.max(0, (y - surface) / pillar.height);
            double radius = pillar.radius * (1.0 - fraction * 0.35)
                    + smoothNoise3D(x, y, z, pillar.seed ^ 0x55AA11L, 3.0) * 0.7;
            if (pillar.distanceSq <= radius * radius) return true;
        }
        return false;
    }

    private record Pillar(long seed, double radius, double height, double distanceSq) {}
    private record Arch(long seed, double peak, double thickness) {}
    private static final Pillar[] NO_PILLARS = {};
    private static final Arch[] NO_ARCHES = {};

    private static Pillar[] pillars(int x, int z, long seed) {
        var result = new ArrayList<Pillar>();
        int cellX = (int) Math.floor(x / 32.0);
        int cellZ = (int) Math.floor(z / 32.0);

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int cx = cellX + dx;
                int cz = cellZ + dz;
                long cellSeed = seed ^ ((long) cx * 341873128712L + (long) cz * 132897987541L + 0xA8B9C0L);
                double hasPillar = (hashNoise(cx, 0, cz, cellSeed) + 1.0) * 0.5;
                if (hasPillar < 0.58) continue; // ~42% of cells have a pillar

                double px = cx * 32.0 + 6.0 + ((hashNoise(cx, 1, cz, cellSeed) + 1.0) * 0.5) * 20.0;
                double pz = cz * 32.0 + 6.0 + ((hashNoise(cx, 2, cz, cellSeed) + 1.0) * 0.5) * 20.0;
                double pRadius = 2.5 + ((hashNoise(cx, 3, cz, cellSeed) + 1.0) * 0.5) * 3.5; // 2.5 .. 6.0 radius
                double pHeight = 15.0 + ((hashNoise(cx, 4, cz, cellSeed) + 1.0) * 0.5) * 30.0; // 15 .. 45 height

                double distSq = (x - px) * (x - px) + (z - pz) * (z - pz);
                if (distSq <= (pRadius + 0.7) * (pRadius + 0.7)) {
                    result.add(new Pillar(cellSeed, pRadius, pHeight, distSq));
                }
            }
        }
        return result.toArray(NO_PILLARS);
    }

    private static Arch[] arches(int x, int z, long seed) {
        var result = new ArrayList<Arch>();
        int cellX = (int) Math.floor(x / 48.0);
        int cellZ = (int) Math.floor(z / 48.0);

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int cx = cellX + dx;
                int cz = cellZ + dz;
                long cellSeed = seed ^ ((long) cx * 98712365412L + (long) cz * 74125896325L + 0xFE11C2L);
                double hasArch = (hashNoise(cx, 0, cz, cellSeed) + 1.0) * 0.5;
                if (hasArch < 0.65) continue; // ~35% of cells have an arch

                double ax = cx * 48.0 + 10.0 + ((hashNoise(cx, 1, cz, cellSeed) + 1.0) * 0.5) * 28.0;
                double az = cz * 48.0 + 10.0 + ((hashNoise(cx, 2, cz, cellSeed) + 1.0) * 0.5) * 28.0;
                double angle = ((hashNoise(cx, 3, cz, cellSeed) + 1.0) * 0.5) * Math.PI;
                double spanLen = 14.0 + ((hashNoise(cx, 4, cz, cellSeed) + 1.0) * 0.5) * 12.0; // 14 .. 26 blocks
                double archH = 10.0 + ((hashNoise(cx, 5, cz, cellSeed) + 1.0) * 0.5) * 8.0;   // 10 .. 18 blocks
                double thick = 3.2 + ((hashNoise(cx, 6, cz, cellSeed) + 1.0) * 0.5) * 1.8;   // 3.2 .. 5.0 thickness
                double width = 5.0 + ((hashNoise(cx, 7, cz, cellSeed) + 1.0) * 0.5) * 4.0;   // 5.0 .. 9.0 width

                double cosA = Math.cos(angle);
                double sinA = Math.sin(angle);
                double dX = x - ax;
                double dZ = z - az;
                double u = dX * cosA + dZ * sinA;     // along arch span
                double v = -dX * sinA + dZ * cosA;    // perpendicular to arch

                double halfSpan = spanLen * 0.5;
                double halfW = width * 0.5;
                if (Math.abs(u) <= halfSpan && Math.abs(v) <= halfW) {
                    double uNorm = u / halfSpan;
                    double archPeak = archH * (1.0 - uNorm * uNorm);
                    result.add(new Arch(cellSeed, archPeak, thick));
                }
            }
        }
        return result.toArray(NO_ARCHES);
    }
}
