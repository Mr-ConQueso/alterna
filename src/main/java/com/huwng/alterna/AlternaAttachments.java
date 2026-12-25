package com.huwng.alterna;

import com.huwng.alterna.vine.VineConnection;
import com.mojang.serialization.Codec;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Player and chunk data attached to their respective owners. */
public class AlternaAttachments {

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Alterna.MODID);

    // Transient between the raw and top-layer feature passes of this chunk.
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Map<Long, List<BlockPos>>>> KAPOK_ANCHORS =
            ATTACHMENT_TYPES.register("kapok_anchors",
                    () -> AttachmentType.<Map<Long, List<BlockPos>>>builder(() -> new HashMap<>()).build());

    // Pending endpoints persist on the originating chunk until both chunks have loaded.
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<List<VineConnection>>> PENDING_VINES =
            ATTACHMENT_TYPES.register("pending_vines", () -> AttachmentType.<List<VineConnection>>builder(() -> List.of())
                    .serialize(VineConnection.CODEC.listOf().fieldOf("connections")).build());

    // Server-thread work queue. Chunk loads repopulate it after reopening a level.
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<LinkedHashSet<ChunkPos>>> VINE_CHUNKS =
            ATTACHMENT_TYPES.register("vine_chunks", () -> AttachmentType.builder(() -> new LinkedHashSet<ChunkPos>()).build());

    // How many blocks the player has fallen since dropping below the Abyss
    // trigger height (see VoidFallHandler.VOID_START_Y). Reset whenever the
    // player is no longer below that height, or once it crosses the threshold
    // and the teleport fires.
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Double>> VOID_FALL_DISTANCE =
            ATTACHMENT_TYPES.register("void_fall_distance",
                    () -> AttachmentType.builder(() -> 0.0d)
                            .serialize(Codec.DOUBLE.fieldOf("value"))
                            .build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<com.huwng.alterna.gravity.GravityData>> GRAVITY_DATA =
            ATTACHMENT_TYPES.register("gravity_data",
                    () -> AttachmentType.builder(com.huwng.alterna.gravity.GravityData::new)
                            .serialize(com.huwng.alterna.gravity.GravityData.CODEC)
                            .sync(com.huwng.alterna.gravity.GravityData.STREAM_CODEC)
                            .build());


}
