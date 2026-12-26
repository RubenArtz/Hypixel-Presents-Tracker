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

package artzstudio.dev.hypixel_gift.client.interaction;

import artzstudio.dev.hypixel_gift.app.TrackerService;
import artzstudio.dev.hypixel_gift.client.detection.HeadDetectionManager;
import artzstudio.dev.hypixel_gift.domain.model.DetectedHead;
import artzstudio.dev.hypixel_gift.domain.tracking.HeadRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.time.Instant;
import java.util.function.Supplier;

/**
 * Turns clicks on detected heads into collector registry transitions.
 *
 * <p>The aimed head is always resolved fresh from the block under the
 * crosshair, so interactions work in protected areas where blocks cannot be
 * broken. The mod only has collector mode:</p>
 *
 * <ul>
 *   <li><b>Left click</b>: marks the aimed confirmed gift as collected; it is no
 *       longer numbered and its box disappears. It never confirms pending
 *       heads.</li>
 *   <li><b>Right click</b> on an already tracked head: discards it (it stops
 *       being drawn and numbered) or restores it when it was discarded. Vanilla
 *       use is only cancelled when this happens.</li>
 * </ul>
 *
 * <p>Left click is observed from the {@code Minecraft.startAttack()} mixin and
 * right click from the {@code Minecraft.startUseItem()} mixin.</p>
 */
public final class HeadInteractionHandler {
    private static volatile HeadInteractionHandler active;

    private final HeadRegistry registry;
    private final HeadDetectionManager detectionManager;
    private final TrackerService trackerService;
    private final Supplier<String> currentMapId;
    /**
     * Suppresses the repeated right-click discard while the use key stays held
     * down: cancelling {@code startUseItem} keeps the vanilla right-click delay
     * at zero, so the handler is called every tick until the key is released.
     */
    private boolean useSuppressed;

    public HeadInteractionHandler(HeadRegistry registry, HeadDetectionManager detectionManager,
                                  TrackerService trackerService, Supplier<String> currentMapId) {
        this.registry = registry;
        this.detectionManager = detectionManager;
        this.trackerService = trackerService;
        this.currentMapId = currentMapId;
        active = this;
    }

    /**
     * Static entrypoint used by {@code MinecraftAttackMixin} (left click).
     */
    public static void onAttackClick(Minecraft minecraft) {
        HeadInteractionHandler handler = active;
        if (handler == null) {
            return;
        }
        handler.handleAttack(minecraft);
    }

    /**
     * Static entrypoint used by {@code MinecraftUseMixin} (right click).
     *
     * @return {@code true} when the vanilla right click must be cancelled
     */
    public static boolean onUseClick(Minecraft minecraft) {
        HeadInteractionHandler handler = active;
        return handler != null && handler.handleUse(minecraft);
    }

    private static Component collectFeedback(HeadRegistry.CollectResult result, DetectedHead head) {
        return switch (result.outcome()) {
            case COLLECTED -> Component
                    .translatable("message.presents_tracker.collected", head.x(), head.y(), head.z())
                    .withStyle(ChatFormatting.GREEN);
            case ALREADY_COLLECTED -> Component
                    .translatable("message.presents_tracker.already_collected", head.x(), head.y(), head.z())
                    .withStyle(ChatFormatting.GRAY);
            case NOT_CONFIRMED -> Component
                    .translatable("message.presents_tracker.not_confirmed", head.x(), head.y(), head.z())
                    .withStyle(ChatFormatting.GRAY);
        };
    }

    // ------------------------------------------------------------ left click

    private static Component discardFeedback(HeadRegistry.ClickResult result, DetectedHead head) {
        return switch (result.outcome()) {
            case DISCARDED -> Component
                    .translatable("message.presents_tracker.discarded", head.x(), head.y(), head.z())
                    .withStyle(ChatFormatting.GRAY);
            case RESTORED -> Component
                    .translatable("message.presents_tracker.restored", head.x(), head.y(), head.z())
                    .withStyle(ChatFormatting.WHITE);
            case RESTORED_FOUND -> Component
                    .translatable("message.presents_tracker.restored_found", head.x(), head.y(), head.z())
                    .withStyle(ChatFormatting.AQUA);
            case FOUND, ALREADY_FOUND -> Component
                    .translatable("message.presents_tracker.already_found", head.x(), head.y(), head.z())
                    .withStyle(ChatFormatting.GRAY);
        };
    }

    // ----------------------------------------------------------- right click

    /**
     * Client tick: re-arms the right-click discard once the use key is released.
     */
    public void tick(Minecraft minecraft) {
        if (minecraft == null || minecraft.player == null || minecraft.level == null || minecraft.options == null
                || minecraft.options.keyUse == null || !minecraft.options.keyUse.isDown()) {
            useSuppressed = false;
        }
    }

    // ------------------------------------------------------------- action key

    private void handleAttack(Minecraft minecraft) {
        DetectedHead head = aimedHead(minecraft);
        if (head == null) {
            return;
        }

        long versionBefore = registry.version();
        HeadRegistry.CollectResult result = registry.collect(head, Instant.now());
        minecraft.player.sendOverlayMessage(collectFeedback(result, head));
        if (registry.version() != versionBefore) {
            trackerService.saveNow("collect " + result.outcome());
        }
    }

    private boolean handleUse(Minecraft minecraft) {
        if (minecraft == null || minecraft.player == null || minecraft.level == null
                || minecraft.gui != null && minecraft.gui.screen() != null) {
            useSuppressed = false;
            return false;
        }
        if (minecraft.options == null || minecraft.options.keyUse == null || !minecraft.options.keyUse.isDown()) {
            useSuppressed = false;
        }

        DetectedHead head = aimedHead(minecraft);
        if (head == null || !registry.hasRecordAt(head.mapId(), head.x(), head.y(), head.z())) {
            return false;
        }
        if (useSuppressed) {
            return true;
        }

        boolean knownGift = trackerService.settings().isGiftSignaturesEnabled()
                && trackerService.giftSignatures().matches(head.textureId());
        HeadRegistry.ClickResult result = registry.applyUnmark(head, Instant.now(), knownGift);
        minecraft.player.sendOverlayMessage(discardFeedback(result, head));
        trackerService.saveNow("discard " + result.outcome());
        useSuppressed = true;
        return true;
    }

    /**
     * Head under the crosshair, or {@code null} when not aiming at a skull/head in a known map.
     */
    private DetectedHead aimedHead(Minecraft minecraft) {
        if (minecraft == null || minecraft.player == null || minecraft.level == null) {
            return null;
        }
        if (minecraft.gui.screen() != null) {
            return null;
        }
        if (!(minecraft.hitResult instanceof BlockHitResult blockHit) || blockHit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        if (currentMapId.get() == null) {
            return null;
        }

        BlockPos pos = blockHit.getBlockPos();
        return detectionManager.detectAt(minecraft.level, pos);
    }
}
