package com.huwng.alterna.worldgen;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.GZIPOutputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Injected only into a disposable copy by run.py. */
public final class RiftBenchmark {
    private static void batch(ServerLevel level, String name, int cx, int cz) {
        System.out.println("BATCH " + name);
        long start = System.nanoTime();
        for (int x = cx - 2; x <= cx + 2; x++) {
            for (int z = cz - 2; z <= cz + 2; z++) {
                level.getChunk(x, z, ChunkStatus.FULL, true);
            }
        }
        System.out.println("TIME " + name + " " + (System.nanoTime() - start));
    }

    // One file per section Y, X, Z traversal of the 5x5 sample. Reconcile palettes across JVMs.
    private static void snapshot(ServerLevel level, String name, int cx, int cz) throws IOException {
        var palette = new LinkedHashMap<BlockState, Integer>();
        var biomes = new LinkedHashMap<String, Integer>();
        try (var blocks = stream(name); var quart = stream(name + "-biomes")) {
            for (int y = -704; y < 320; y += 16) {
                for (int x = cx - 2; x <= cx + 2; x++) {
                    for (int z = cz - 2; z <= cz + 2; z++) {
                        var chunk = level.getChunk(x, z);
                        var section = chunk.getSection(chunk.getSectionIndex(y));
                        for (int i = 0; i < 4096; i++) {
                            var state = section.getBlockState(i & 15, i >> 8, (i >> 4) & 15);
                            blocks.writeShort(palette.computeIfAbsent(state, k -> palette.size()));
                        }
                        for (int i = 0; i < 64; i++) {
                            String key = section.getNoiseBiome(i & 3, i >> 4, (i >> 2) & 3)
                                    .unwrapKey().orElseThrow().identifier().toString();
                            quart.writeShort(biomes.computeIfAbsent(key, k -> biomes.size()));
                        }
                    }
                }
            }
        }
        writePalette(name, palette);
        writePalette(name + "-biomes", biomes);
    }

    private static DataOutputStream stream(String name) throws IOException {
        return new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(Path.of(name + ".gz")))));
    }

    private static void writePalette(String name, Map<?, Integer> palette) throws IOException {
        if (palette.size() > 65536) throw new IllegalStateException("Palette overflow");
        Files.write(Path.of(name + ".txt"), palette.keySet().stream().map(Object::toString).toList());
    }

    public static void run(ServerLevel level) {
        System.out.println("ENV " + level.getSeed() + " " + level.getMinY() + " " + level.getMaxY()
                + " " + level.dimensionTypeRegistration().unwrapKey().orElseThrow().identifier()
                + " " + level.getChunkSource().getGenerator().getClass().getSimpleName());
        batch(level, "warm", 16, 10);
        batch(level, "farA", 40, 10);
        batch(level, "farB", 64, 10);
        batch(level, "outer", 158, -31);
        batch(level, "core", 182, -7);
        long start = System.nanoTime();
        var result = GiantCrackParams.findNearestCrack(level, BlockPos.ZERO, 16);
        System.out.println("SEARCH " + (System.nanoTime() - start) + " " + result);
        try {
            snapshot(level, "core", 182, -7);
            snapshot(level, "outer", 158, -31);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        System.out.println("RIFT BENCHMARK COMPLETE");
    }
}
