package com.huwng.alterna.worldgen;

import com.huwng.alterna.Alterna;
import com.huwng.alterna.AlternaAttachments;
import com.huwng.alterna.block.ModBlocks;
import com.huwng.alterna.vine.VineConnection;
import com.huwng.alterna.vine.VineSavedData;
import com.huwng.alterna.vine.network.VineSyncConnectionsPayload;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Worldgen workers only write to their own chunk. Live vine data belongs to the server thread. */
@EventBusSubscriber(modid = Alterna.MODID)
public final class GeneratedVines {
    private GeneratedVines() {}

    static boolean supports(BlockState state) {
        return state.isSolid() || state.is(ModBlocks.ROOTSHROOM_STEM.get()) || state.is(ModBlocks.ROOTSHROOM_LEAVES.get());
    }

    private static UUID endpoints(BlockPos a, BlockPos b) {
        return new UUID(Math.min(a.asLong(), b.asLong()), Math.max(a.asLong(), b.asLong()));
    }

    public static void propose(WorldGenLevel level, BlockPos start, BlockPos end) {
        var chunk = level.getChunk(start);
        var list = new ArrayList<>(chunk.getData(AlternaAttachments.PENDING_VINES));
        list.add(new VineConnection(endpoints(start, end), start.immutable(), end.immutable()));
        chunk.setData(AlternaAttachments.PENDING_VINES, List.copyOf(list));
        // Direct feature placement in an already loaded world has no subsequent chunk promotion.
        if (level instanceof ServerLevel server) server.getData(AlternaAttachments.VINE_CHUNKS).add(chunk.getPos());
    }

    @SubscribeEvent
    public static void loaded(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && event.getChunk().hasData(AlternaAttachments.PENDING_VINES)) {
            level.getData(AlternaAttachments.VINE_CHUNKS).add(event.getChunk().getPos());
        }
    }

    @SubscribeEvent
    public static void unloaded(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            var queue = level.getExistingDataOrNull(AlternaAttachments.VINE_CHUNKS);
            if (queue != null) queue.remove(event.getChunk().getPos());
        }
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var queue = level.getExistingDataOrNull(AlternaAttachments.VINE_CHUNKS);
        if (queue == null || queue.isEmpty()) return;
        var source = level.getChunkSource();
        var data = VineSavedData.get(level);
        HashSet<UUID> existing = null;
        boolean changed = false;
        int budget = Math.min(32, queue.size());
        for (int i = 0; i < budget; i++) {
            var pos = queue.removeFirst();
            var chunk = source.getChunkNow(pos.x(), pos.z());
            if (chunk == null) {
                queue.add(pos);
                continue;
            }
            var pending = chunk.getExistingDataOrNull(AlternaAttachments.PENDING_VINES);
            if (pending == null) continue;
            var waiting = new ArrayList<VineConnection>();
            for (var vine : pending) {
                var a = vine.posA();
                var b = vine.posB();
                var target = source.getChunkNow(b.getX() >> 4, b.getZ() >> 4);
                if (target == null) {
                    waiting.add(vine);
                    continue;
                }
                if (!supports(chunk.getBlockState(a)) || !supports(target.getBlockState(b))) continue;
                if (existing == null) {
                    existing = new HashSet<>();
                    for (var stored : data.getConnections()) existing.add(endpoints(stored.posA(), stored.posB()));
                }
                if (existing.add(vine.id())) changed |= data.addConnection(vine);
            }
            if (waiting.isEmpty()) chunk.removeData(AlternaAttachments.PENDING_VINES);
            else {
                if (waiting.size() != pending.size()) chunk.setData(AlternaAttachments.PENDING_VINES, List.copyOf(waiting));
                queue.add(pos);
            }
        }
        if (changed && !level.players().isEmpty()) {
            PacketDistributor.sendToPlayersInDimension(level, VineSyncConnectionsPayload.fromConnections(data.getConnections()));
        }
    }
}
