package com.huwng.alterna.gametest;

import com.huwng.alterna.Alterna;
import com.huwng.alterna.vine.VineSavedData;
import com.huwng.alterna.worldgen.GeneratedVines;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class RiftGameTests {
    private RiftGameTests() {}

    public static void register(IEventBus bus) {
        DeferredRegister<Consumer<GameTestHelper>> tests = DeferredRegister.create(Registries.TEST_FUNCTION, Alterna.MODID);
        tests.register("rift_height", () -> RiftGameTests::height);
        tests.register("generated_vines", () -> RiftGameTests::vines);
        tests.register(bus);
    }

    private static void height(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var legacy = access.lookupOrThrow(Registries.DIMENSION_TYPE).getValueOrThrow(BuiltinDimensionTypes.OVERWORLD);
        helper.assertValueEqual(legacy.minY(), -2032, "Old save minimum");
        helper.assertValueEqual(legacy.height(), 4064, "Old save height");
        var presets = access.lookupOrThrow(Registries.WORLD_PRESET);
        var normal = presets.getValueOrThrow(WorldPresets.NORMAL).overworld().orElseThrow().type();
        helper.assertValueEqual(normal.unwrapKey().orElseThrow().identifier(), Alterna.id("compact_overworld"), "New level type");
        helper.assertValueEqual(normal.value().minY(), -704, "New minimum");
        helper.assertValueEqual(normal.value().height(), 64 * 16, "New height");
        helper.succeed();
    }

    private static void vines(GameTestHelper helper) {
        var level = helper.getLevel();
        var a = helper.absolutePos(BlockPos.ZERO);
        var b = a.above(2);
        var oldA = level.getBlockState(a);
        var oldMiddle = level.getBlockState(a.above());
        var oldB = level.getBlockState(b);
        level.setBlock(a, Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(a.above(), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(b, Blocks.STONE.defaultBlockState(), 2);
        GeneratedVines.propose(level, a, b);
        GeneratedVines.propose(level, b, a);
        GeneratedVines.propose(level, a, a.above());
        helper.runAfterDelay(3, () -> {
            var data = VineSavedData.get(level);
            var matches = data.getConnections().stream()
                    .filter(v -> v.posA().equals(a) || v.posB().equals(a)).toList();
            for (var vine : matches) data.removeConnection(vine.id());
            level.setBlock(a, oldA, 2);
            level.setBlock(a.above(), oldMiddle, 2);
            level.setBlock(b, oldB, 2);
            helper.assertValueEqual(matches.size(), 1, "One supported connection after deduplication");
            helper.assertValueEqual(matches.getFirst().posB(), b, "Destination");
            helper.succeed();
        });
    }
}
