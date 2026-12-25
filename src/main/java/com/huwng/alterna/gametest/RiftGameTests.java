package com.huwng.alterna.gametest;

import com.huwng.alterna.Alterna;
import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class RiftGameTests {
    private RiftGameTests() {}

    public static void register(IEventBus bus) {
        DeferredRegister<Consumer<GameTestHelper>> tests = DeferredRegister.create(Registries.TEST_FUNCTION, Alterna.MODID);
        tests.register("rift_height", () -> RiftGameTests::height);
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
}
