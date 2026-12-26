/*
 * # Personal Use Only License (PUOL)
 *
 * Copyright (c) 2026 RubenArtz, Artz Studio
 *
 * All rights reserved.
 *
 *
 * Permission is hereby granted to any individual to access, download, use, copy, modify, and create derivative works of this software, exclusively for personal and non-commercial purposes, subject to the conditions of this license.
 *
 *
 * You are permitted to:
 *
 * - Publish forks of this software.
 * - Distribute original or modified versions publicly.
 * - Share your modifications with other individuals.
 * - Publish derivative works on platforms such as GitHub.
 *
 * All redistributed copies and derivative works must retain this license and the original copyright notices.
 *
 * Redistribution is permitted only for personal, non-commercial purposes and must not involve selling, commercial exploitation, or charging for access to the software.
 *
 *
 * You may NOT:
 *
 * - Sell this software or any derivative works.
 * - Use this software for commercial purposes.
 * - Offer this software as a paid service or product.
 * - Monetize this software or derivative works.
 * - Sublicense this software for commercial purposes.
 * - Remove or alter the original copyright notices or license terms.
 * - Use this software in commercial products, services, or business operations without prior written authorization.
 *
 *
 * Personal use includes learning, experimentation, development, research, and personal projects that are not intended for commercial exploitation.
 *
 *
 * THIS SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE, AND NON-INFRINGEMENT.
 *
 * IN NO EVENT SHALL THE COPYRIGHT HOLDER BE LIABLE FOR ANY CLAIM, DAMAGES, OR OTHER LIABILITY ARISING FROM THE USE OF THIS SOFTWARE.
 *
 *
 * All original intellectual property rights remain with the original copyright holder.
 *
 * Publishing a fork or derivative work does not transfer ownership of the original software.
 *
 *
 * Any permissions not expressly granted by this license are reserved by the copyright holder.
 *
 * For commercial licensing or additional permissions, contact the copyright holder.
 */

package artzstudio.dev.hypixel_gift.client.detection;

import artzstudio.dev.hypixel_gift.app.TrackerService;
import artzstudio.dev.hypixel_gift.domain.identity.HeadIdentifier;
import artzstudio.dev.hypixel_gift.domain.model.DetectedHead;
import artzstudio.dev.hypixel_gift.domain.model.HeadGeometry;
import artzstudio.dev.hypixel_gift.domain.model.HeadType;
import artzstudio.dev.hypixel_gift.domain.tracking.HeadRegistry;
import com.mojang.authlib.GameProfile;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.time.Instant;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Finds skull/head blocks in the loaded world and converts them to
 * {@link DetectedHead} descriptions.
 *
 * <p>Detection is event driven (chunk load, block entity load) with a cheap
 * periodic rescan of the chunks that are already loaded (every 2 seconds) to
 * pick up heads placed by other players and late profile/texture updates.
 * Heads are not registered just for being detected: when the head's texture
 * (decoded from the profile's base64 {@code textures} property) matches a
 * known gift signature, it is registered directly as FOUND (blue box). Every
 * other head stays untracked until the player clicks it (left click marks a
 * real gift, right click discards) or its texture matches a pattern later.
 * Heads that are already registered only get their metadata refreshed, which
 * preserves their state (FOUND stays blue, DISCARDED stays hidden) and the
 * discovered date, never creates duplicates, and upgrades a legacy pending
 * head to FOUND as soon as its texture matches a gift pattern.</p>
 */
public final class HeadDetectionManager {
    private static final int PERIODIC_RESCAN_TICKS = 40;
    private static final int PENDING_RESCAN_ATTEMPTS = 100;
    private static final int MAX_PENDING_RESCANS = 2048;

    private final HeadRegistry registry;
    private final TrackerService trackerService;
    private final Supplier<String> currentMapId;
    private final LongOpenHashSet loadedChunks = new LongOpenHashSet();
    private final Map<BlockPos, Integer> pendingProfileRescans = new HashMap<>();
    private boolean rescanAllRequested = true;
    private boolean captureViewChunksRequested = true;
    private int rescanTimer;

    public HeadDetectionManager(HeadRegistry registry, TrackerService trackerService,
                                Supplier<String> currentMapId) {
        this.registry = registry;
        this.trackerService = trackerService;
        this.currentMapId = currentMapId;
    }

    // ------------------------------------------------------------- events

    /**
     * World-space box hugging the real block shape (standing or wall head).
     */
    private static double[] computeBox(ClientLevel level, BlockPos pos, BlockState state) {
        try {
            VoxelShape shape = state.getShape(level, pos);
            if (!shape.isEmpty()) {
                AABB bounds = shape.bounds();
                double inflate = HeadGeometry.SHAPE_INFLATION;
                if (bounds.getXsize() > 0.0 && bounds.getYsize() > 0.0 && bounds.getZsize() > 0.0) {
                    return HeadGeometry.fromLocalBounds(pos.getX(), pos.getY(), pos.getZ(),
                            bounds.minX - inflate, bounds.minY - inflate, bounds.minZ - inflate,
                            bounds.maxX + inflate, bounds.maxY + inflate, bounds.maxZ + inflate);
                }
            }
        } catch (RuntimeException exception) {
            // Fall through to the default standing-head box.
        }

        return HeadGeometry.fallbackBox(pos.getX(), pos.getY(), pos.getZ());
    }

    public void onChunkLoad(ClientLevel level, LevelChunk chunk) {
        if (level == null || chunk == null) {
            return;
        }

        loadedChunks.add(chunk.getPos().pack());
        String mapId = currentMapId.get();
        if (mapId == null) {
            rescanAllRequested = true;
            return;
        }

        scanChunk(level, chunk, mapId);
    }

    public void onChunkUnload(LevelChunk chunk) {
        if (chunk == null) {
            return;
        }

        loadedChunks.remove(chunk.getPos().pack());
        // Pending entries inside the unloaded chunk are dropped on their next
        // rescan (the block entity is no longer there).
    }

    public void onBlockEntityLoad(BlockEntity blockEntity, ClientLevel level) {
        if (level == null || !(blockEntity instanceof SkullBlockEntity skull)) {
            return;
        }

        String mapId = currentMapId.get();
        if (mapId == null) {
            rescanAllRequested = true;
            return;
        }

        DetectedHead head = describe(level, skull.getBlockPos(), skull.getBlockState(), skull.getOwnerProfile(), mapId);
        if (head != null) {
            process(head);
        }
    }

    public void onBlockEntityUnload(BlockEntity blockEntity) {
        if (blockEntity instanceof SkullBlockEntity) {
            pendingProfileRescans.remove(blockEntity.getBlockPos());
        }
    }

    public void onLevelChange() {
        reset();
    }

    public void onMapChanged() {
        pendingProfileRescans.clear();
        rescanAllRequested = true;
        rescanTimer = 0;
    }

    // --------------------------------------------------------------- tick

    /**
     * Forgets every chunk and pending position; called when changing level or
     * leaving a world. The next tick re-captures the chunks already loaded around
     * the player, in case they loaded before this reset ran.
     */
    public void reset() {
        loadedChunks.clear();
        pendingProfileRescans.clear();
        rescanAllRequested = true;
        captureViewChunksRequested = true;
        rescanTimer = 0;
    }

    // ---------------------------------------------------------- detection

    public void tick(Minecraft mc) {
        String mapId = currentMapId.get();
        if (mc == null || mc.level == null || mapId == null) {
            return;
        }

        if (captureViewChunksRequested) {
            captureViewChunksRequested = false;
            captureViewChunks(mc, mc.level);
        }

        if (rescanAllRequested) {
            rescanAllRequested = false;
            scanAllLoadedChunks(mc.level, mapId);
        }

        if (!pendingProfileRescans.isEmpty()) {
            rescanPending(mc.level, mapId);
        }

        rescanTimer++;
        if (rescanTimer >= PERIODIC_RESCAN_TICKS) {
            rescanTimer = 0;
            scanAllLoadedChunks(mc.level, mapId);
        }
    }

    /**
     * Freshly detects the head at {@code pos} on the current map. Returns
     * {@code null} when the block is not a skull/head or the map is unknown.
     */
    public DetectedHead detectAt(ClientLevel level, BlockPos pos) {
        return detectAt(level, pos, currentMapId.get());
    }

    DetectedHead detectAt(ClientLevel level, BlockPos pos, String mapId) {
        if (level == null || pos == null || mapId == null) {
            return null;
        }

        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof AbstractSkullBlock)) {
            return null;
        }

        ResolvableProfile owner = null;
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity instanceof SkullBlockEntity skull) {
            owner = skull.getOwnerProfile();
        }

        return describe(level, pos, state, owner, mapId);
    }

    /**
     * Adds every full chunk currently loaded around the player to {@link #loadedChunks}.
     */
    private void captureViewChunks(Minecraft mc, ClientLevel level) {
        if (mc == null || mc.player == null) {
            captureViewChunksRequested = true;
            return;
        }

        ChunkPos center = mc.player.chunkPosition();
        int radius = Math.max(2, mc.options.getEffectiveRenderDistance());
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int chunkX = center.x() + dx;
                int chunkZ = center.z() + dz;
                LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
                if (chunk != null) {
                    loadedChunks.add(ChunkPos.pack(chunkX, chunkZ));
                }
            }
        }
    }

    private void scanAllLoadedChunks(ClientLevel level, String mapId) {
        LongIterator iterator = loadedChunks.iterator();
        while (iterator.hasNext()) {
            long packed = iterator.nextLong();
            int chunkX = ChunkPos.getX(packed);
            int chunkZ = ChunkPos.getZ(packed);
            LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
            if (chunk != null) {
                scanChunk(level, chunk, mapId);
            }
        }
    }

    private void scanChunk(ClientLevel level, LevelChunk chunk, String mapId) {
        for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
            if (blockEntity instanceof SkullBlockEntity skull) {
                DetectedHead head = describe(level, skull.getBlockPos(), skull.getBlockState(), skull.getOwnerProfile(), mapId);
                if (head != null) {
                    process(head);
                }
            }
        }
    }

    private void process(DetectedHead head) {
        BlockPos pos = new BlockPos(head.x(), head.y(), head.z());

        // Plain heads are no longer auto-registered; matching gift textures
        // become FOUND (blue) right away and existing heads refresh their
        // metadata keeping FOUND / DISCARDED (a legacy pending head whose
        // texture matches a pattern is upgraded to FOUND).
        registry.registerFromDetection(head, Instant.now(), isKnownGift(head));

        boolean missingProfileData = HeadType.PLAYER.name().equals(head.headType())
                && (head.textureId() == null || head.profileName() == null);
        if (missingProfileData && pendingProfileRescans.size() < MAX_PENDING_RESCANS) {
            // The client may receive the skin property a few ticks after the block
            // entity itself; keep rescanning this position for a short while.
            pendingProfileRescans.putIfAbsent(pos, PENDING_RESCAN_ATTEMPTS);
        } else if (!missingProfileData) {
            pendingProfileRescans.remove(pos);
        }
    }

    /**
     * Whether the head's texture matches a known gift pattern and pattern matching is enabled.
     */
    private boolean isKnownGift(DetectedHead head) {
        return trackerService.settings().isGiftSignaturesEnabled()
                && trackerService.giftSignatures() != null
                && trackerService.giftSignatures().matches(head.textureId());
    }

    private void rescanPending(ClientLevel level, String mapId) {
        Iterator<Map.Entry<BlockPos, Integer>> iterator = pendingProfileRescans.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<BlockPos, Integer> entry = iterator.next();
            BlockPos pos = entry.getKey();
            int remaining = entry.getValue() - 1;
            DetectedHead head = detectAt(level, pos, mapId);

            if (head == null) {
                iterator.remove();
                continue;
            }

            registry.registerFromDetection(head, Instant.now(), isKnownGift(head));

            boolean complete = head.textureId() != null && head.profileName() != null;
            if (complete || remaining <= 0) {
                iterator.remove();
            } else {
                entry.setValue(remaining);
            }
        }
    }

    private DetectedHead describe(ClientLevel level, BlockPos pos, BlockState state, ResolvableProfile owner, String mapId) {
        if (!(state.getBlock() instanceof AbstractSkullBlock)) {
            return null;
        }

        String blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        String headType = HeadIdentifier.headType(blockId);
        String textureId = null;
        String profileName = null;
        String profileId = null;

        if (owner != null) {
            try {
                GameProfile profile = owner.partialProfile();
                textureId = HeadIdentifier.extractTextureId(profile);
                profileName = profile.name();
                profileId = profile.id() == null ? null : profile.id().toString();
            } catch (RuntimeException exception) {
                // Unresolved/corrupt profile: the head is still detected, just without metadata.
            }
        }

        double[] box = computeBox(level, pos, state);
        return new DetectedHead(mapId, pos.getX(), pos.getY(), pos.getZ(), headType, textureId, profileName, profileId, box);
    }
}
