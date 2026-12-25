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
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldGenSettings;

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

    // Store sections ordered by Y, chunk X, chunk Z. Reconcile palettes across JVMs.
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
        if (Files.exists(Path.of("legacy.dat"))) {
            checkSave(level, "legacy.dat", "minecraft:overworld", -2032, 4064);
            checkSave(level, "compact.dat", "alterna:compact_overworld", -704, 1024);
            System.out.println("RIFT BENCHMARK COMPLETE");
            return;
        }
        if (Boolean.getBoolean("rift.ledges")) {
            // Seed 0. Sample the two large special ledges on opposite ends of the rift.
            batch(level, "lichen", 176, -1);
            batch(level, "rootshroom", 193, -13);
            try {
                snapshot(level, "lichen", 176, -1);
                snapshot(level, "rootshroom", 193, -13);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            System.out.println("RIFT BENCHMARK COMPLETE");
            return;
        }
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

    private static void checkSave(ServerLevel level, String file, String key, int minY, int height) {
        try {
            var nbt = NbtIo.readCompressed(Path.of(file), NbtAccounter.create(1 << 20));
            var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            var settings = WorldGenSettings.CODEC.parse(ops, nbt.get("data")).getOrThrow();
            var type = settings.dimensions().get(LevelStem.OVERWORLD).orElseThrow().type();
            if (!type.unwrapKey().orElseThrow().identifier().toString().equals(key)
                    || type.value().minY() != minY || type.value().height() != height) {
                throw new IllegalStateException("Unexpected Overworld in " + file);
            }
            System.out.println("SAVE " + file + " " + key + " " + minY + " " + height);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
