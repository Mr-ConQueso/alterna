package benchmark;

import com.huwng.alterna.worldgen.GiantCrackFeature;
import com.huwng.alterna.worldgen.RiftBenchmark;
import com.mojang.serialization.MapCodec;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod("riftbench")
@GameTestHolder("riftbench")
public class RiftTrial {
    private static final int LOW = -44, HIGH = 8;
    private static final int COUNT = (HIGH - LOW + 1) * 25;
    public static final boolean CUBIC = ModList.get().isLoaded("bettercubicchunks");
    private static final java.util.Set<Integer> placed = ConcurrentHashMap.newKeySet();
    private static final PlacementModifierType<Slices> SLICES = () -> MapCodec.unit(new Slices());

    public RiftTrial(IEventBus bus) {
        var modifiers = DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE, "riftbench");
        modifiers.register("slices", () -> SLICES);
        modifiers.register(bus);
        var features = DeferredRegister.create(Registries.FEATURE, "riftbench");
        features.register("carve", CarveFeature::new);
        features.register(bus);
        NeoForge.EVENT_BUS.addListener(RiftTrial::run);
        NeoForge.EVENT_BUS.addListener(RiftTrial::beforeGameTests);
    }

    private static int index(int x, int y, int z) {
        return (y - LOW) * 25 + (x - 180) * 5 + z + 9;
    }

    private static final class Slices extends PlacementModifier {
        @Override public PlacementModifierType<?> type() { return SLICES; }

        @Override
        public Stream<BlockPos> getPositions(PlacementContext ctx, RandomSource random, BlockPos origin) {
            int x = origin.getX() >> 4, z = origin.getZ() >> 4;
            if (Math.abs(x - 182) > 2 || Math.abs(z + 7) > 2) return Stream.empty();
            if (!CUBIC) return Stream.of(origin);
            return IntStream.rangeClosed(LOW, HIGH).mapToObj(sy -> new BlockPos(x * 16, sy * 16 + 8, z * 16));
        }
    }

    private static final class CarveFeature extends GiantCrackFeature {
        CarveFeature() { super(NoneFeatureConfiguration.CODEC); }

        @Override
        public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
            var origin = context.origin();
            int y = origin.getY() >> 4;
            int idx = index(origin.getX() >> 4, y, origin.getZ() >> 4);
            boolean carved = super.place(context);
            if (!carved) throw new IllegalStateException("Rift missing from core");
            if (CUBIC) mark(idx);
            else for (int sy = LOW; sy <= HIGH; sy++) mark(index(origin.getX() >> 4, sy, origin.getZ() >> 4));
            return true;
        }

        private static void mark(int idx) {
            if (idx < 0 || idx >= COUNT || !placed.add(idx)) throw new IllegalStateException("Unexpected section " + idx);
        }
    }

    private static void batch(ServerLevel level, int cx, int cz, boolean cubic) {
        long start = System.nanoTime();
        if (cubic) {
            CubicTrial.generate(level, cx, cz);
        } else {
            for (int x = cx - 2; x <= cx + 2; x++) {
                for (int z = cz - 2; z <= cz + 2; z++) level.getChunk(x, z, ChunkStatus.FULL, true);
            }
        }
        System.out.println("TRIAL " + cx + " " + (System.nanoTime() - start) + " sections " + placed.size());
    }

    private static void run(ServerStartingEvent event) {
        var level = event.getServer().overworld();
        boolean cubic = CUBIC;
        System.out.println("ENGINE cubic=" + cubic + " seed=" + level.getSeed() + " min=" + level.getMinBuildHeight()
                + " maxExclusive=" + level.getMaxBuildHeight() + " " + level.getChunkSource().getGenerator());
        batch(level, 16, 10, cubic);
        batch(level, 40, 10, cubic);
        batch(level, 182, -7, cubic);
        if (placed.size() != COUNT) throw new IllegalStateException("Incomplete carve");
        try {
            RiftBenchmark.snapshot(level, "core", 182, -7);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        System.out.println("CARVED " + placed.size());
        // GameTestServer chooses a random location with no player tickets. Give its
        // test structure real FULL cubes, outside the measurement and validation.
        if (cubic) {
            var random = RandomSource.create(0);
            int x = random.nextIntBetweenInclusive(-14999992, 14999992);
            int z = random.nextIntBetweenInclusive(-14999992, 14999992);
            CubicTrial.prepareTest(level, x >> 4, z >> 4);
        }
    }

    private static void beforeGameTests(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() == 1) event.getServer().overworld().random.setSeed(0);
        if (event.getServer().getTickCount() > 2000) throw new IllegalStateException("GameTest did not start");
    }

    @net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
    @GameTest(template = "bastion/mobs/empty", templateNamespace = "minecraft")
    public static void completed(GameTestHelper helper) { helper.succeed(); }
}
