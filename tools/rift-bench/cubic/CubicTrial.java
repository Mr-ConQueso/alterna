package benchmark;

import dev.fallingcloud.bettercubicchunks.core.CubeStatus;
import dev.fallingcloud.bettercubicchunks.server.ICubicServerLevel;
import dev.fallingcloud.bettercubicchunks.server.tracking.CubeTrackingView;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.server.level.ServerLevel;

final class CubicTrial {
    static void generate(ServerLevel level, int x, int z) {
        if (x == 182 && Boolean.getBoolean("benchmark.mouth")) {
            long start = System.nanoTime();
            request(level, CubeTrackingView.of(x, 4, z, 2, 8, -44, 19), true);
            System.out.println("MOUTH " + (System.nanoTime() - start));
        }
        request(level, CubeTrackingView.of(x, -12, z, 2, 32, -44, 19), false);
    }

    static void prepareTest(ServerLevel level, int x, int z) {
        // The template is at Y -59. GameTestInfo checks entity ticking at Y 0.
        request(level, CubeTrackingView.of(x, -2, z, 1, 3, -44, 19), true);
    }

    private static void request(ServerLevel level, CubeTrackingView view, boolean keepLoaded) {
        var cubic = ((ICubicServerLevel) level).bcc$cubic();
        if (cubic == null) throw new IllegalStateException("Cubic server unavailable");
        var viewer = cubic.addTemporaryViewer(view, 100000);
        long deadline = System.nanoTime() + 120_000_000_000L;
        int[] ready = {0};
        int rounds = 0;
        do {
            if (System.nanoTime() > deadline) {
                throw new IllegalStateException("Timeout at " + ready[0] + " " + cubic.debugSummary());
            }
            level.getChunkSource().tick(() -> true, false);
            for (int i = 0; i < 1000 && level.getServer().pollTask(); i++) {}
            for (int i = 0; i < 1000 && level.getChunkSource().pollTask(); i++) {}
            cubic.lightEngine().tryScheduleUpdate();
            cubic.tick();
            ready[0] = 0;
            view.forEach(key -> {
                if (cubic.statusOf(key) == CubeStatus.FULL) ready[0]++;
            });
            if (++rounds % 5000 == 0) System.out.println("WAIT " + ready[0] + " " + cubic.debugSummary());
            if (ready[0] < view.size()) LockSupport.parkNanos(500000L);
        } while (ready[0] < view.size());
        if (!keepLoaded) {
            System.out.println("FULL " + ready[0]);
            cubic.removeTemporaryViewer(viewer);
        }
    }
}
