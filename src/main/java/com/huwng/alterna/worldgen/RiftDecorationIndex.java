package com.huwng.alterna.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Conservative Y intervals for the expensive per-block tests, in original placement order. */
final class RiftDecorationIndex {
    private static final class Slice {
        private final List<RiftLedge> ledges = new ArrayList<>();
        private final List<RiftGiantLedge> giants = new ArrayList<>();
        private final List<RiftBridge> bridges = new ArrayList<>();

        // Called once after construction. The hot loops iterate arrays without allocating iterators.
        Candidates freeze() {
            return new Candidates(ledges.toArray(RiftLedge[]::new), giants.toArray(RiftGiantLedge[]::new),
                    bridges.toArray(RiftBridge[]::new));
        }
    }

    record Candidates(RiftLedge[] ledges, RiftGiantLedge[] giants, RiftBridge[] bridges) {
        private static final Candidates EMPTY = new Slice().freeze();

        boolean reachesVines(double along, double across, double halfLength, double maxWidth, double radius) {
            for (var ledge : ledges) {
                if (Math.abs(along - ledge.sCenter * halfLength) <= ledge.sHalfLength + radius
                        && Math.abs(across) <= maxWidth + Math.max(6, ledge.reachWidth) + radius) return true;
            }
            for (var giant : giants) {
                if (Math.abs(along - giant.sCenter * halfLength) <= giant.sHalfLength + radius
                        && Math.abs(across) <= maxWidth + Math.max(30, giant.reachWidth) + radius) return true;
            }
            return false;
        }
    }

    private final int top;
    private final Candidates[] slices;

    RiftDecorationIndex(int top, int depth, RiftLedge[] ledges, RiftGiantLedge[] giants, RiftBridge[] bridges) {
        this.top = top;
        Slice[] work = new Slice[depth];
        for (var ledge : ledges) {
            // Cover both the rounded and flat profiles, including bottom noise.
            int low = (int) Math.floor(ledge.yCenter - 1.5 * ledge.yHalfHeight - 0.8);
            int high = (int) Math.ceil(ledge.yCenter + Math.max(1.2, 0.4 * ledge.yHalfHeight + 0.3));
            add(work, low, high, slice -> slice.ledges.add(ledge));
        }
        for (var giant : giants) {
            int low = (int) Math.floor(giant.yTop - giant.pedestalHeight - 4);
            add(work, low, Math.min(-100, giant.yTop), slice -> slice.giants.add(giant));
        }
        for (var bridge : bridges) {
            double tilt = Math.abs(bridge.yTilt);
            double thickness = Math.max(bridge.midThickness, bridge.wallAnchorDepth);
            int low = (int) Math.floor(bridge.yCenter + 1 - tilt - thickness - 1.2);
            int high = (int) Math.ceil(bridge.yCenter + 1 + tilt + 0.2);
            add(work, low, high, slice -> slice.bridges.add(bridge));
        }
        slices = new Candidates[depth];
        for (int i = 0; i < depth; i++) {
            slices[i] = work[i] == null ? Candidates.EMPTY : work[i].freeze();
        }
    }

    private void add(Slice[] work, int low, int high, Consumer<Slice> append) {
        for (int i = Math.max(0, top - high); i < work.length && i <= top - low; i++) {
            if (work[i] == null) work[i] = new Slice();
            append.accept(work[i]);
        }
    }

    Candidates at(int y) {
        return slices[top - y];
    }
}
