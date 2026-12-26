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

package artzstudio.dev.hypixel_gift.client;

import artzstudio.dev.hypixel_gift.HypixelGift;
import artzstudio.dev.hypixel_gift.app.TrackerService;
import artzstudio.dev.hypixel_gift.app.UpdateNotificationGate;
import artzstudio.dev.hypixel_gift.app.VersionNotifier;
import artzstudio.dev.hypixel_gift.client.command.ResetTrackingCommand;
import artzstudio.dev.hypixel_gift.client.detection.HeadDetectionManager;
import artzstudio.dev.hypixel_gift.client.hud.HudManager;
import artzstudio.dev.hypixel_gift.client.interaction.HeadInteractionHandler;
import artzstudio.dev.hypixel_gift.client.map.MapIdentityResolver;
import artzstudio.dev.hypixel_gift.client.render.HeadRenderManager;
import artzstudio.dev.hypixel_gift.domain.tracking.HeadRegistry;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Client entrypoint of Hypixel Presents Tracker.
 *
 * <p>Bootstraps the shared {@link TrackerService} (registry, persistence,
 * configuration and gift patterns) and owns the client-side render, HUD,
 * detection, interaction and command helpers. Client tick work (map detection,
 * chunk scanning, cache refreshes, autosave, key handling) happens on the
 * client thread; the render thread only ever reads immutable snapshots
 * published by {@link HeadRenderManager} and {@link HudManager}.</p>
 */
public final class PresentsTrackerClient implements ClientModInitializer {
    public static final String CONFIG_DIR_NAME = "presents-tracker";
    private final UpdateNotificationGate updateNotificationGate = new UpdateNotificationGate();
    private TrackerService trackerService;
    private HeadDetectionManager detectionManager;
    private HeadRenderManager renderManager;
    private HudManager hudManager;
    private HeadInteractionHandler interactionHandler;
    private KeyMapping toggleHudKey;
    private Minecraft minecraft;
    private volatile String currentMapId;
    private boolean startupWarningDelivered;
    private volatile String localVersion;
    private boolean inServer;

    @Override
    public void onInitializeClient() {
        minecraft = Minecraft.getInstance();

        Path baseDir = FabricLoader.getInstance().getConfigDir().resolve(CONFIG_DIR_NAME);
        trackerService = new TrackerService(baseDir);
        trackerService.load();

        HeadRegistry registry = trackerService.registry();
        renderManager = new HeadRenderManager(registry, trackerService, this::currentMapId, this::minecraft);
        hudManager = new HudManager(registry, trackerService, this::currentMapId, this::minecraft);
        detectionManager = new HeadDetectionManager(registry, trackerService, this::currentMapId);
        interactionHandler = new HeadInteractionHandler(registry, detectionManager, trackerService, this::currentMapId);
        renderManager.refresh();
        hudManager.refresh();

        registerKeyMappings();
        registerEvents();
        ResetTrackingCommand.register(trackerService);
        checkForUpdates();
    }

    private void checkForUpdates() {
        VersionNotifier.readLocalVersion().ifPresent(local -> {
            localVersion = local;
            new VersionNotifier(local).checkForUpdates().thenAccept(latest -> latest.ifPresent(version -> {
                HypixelGift.LOGGER.info("Presents Tracker update available: {} (installed {})", version, local);
                updateNotificationGate.onUpdateAvailable(version);
            }));
        });
    }

    private void registerKeyMappings() {
        KeyMapping.Category category = KeyMapping.Category.register(HypixelGift.id("main"));
        toggleHudKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.presents_tracker.toggle_hud",
                InputConstants.Type.KEYBOARD, InputConstants.KEY_H, category));
    }

    private void registerEvents() {
        ClientTickEvents.END_CLIENT_TICK.register(this::onEndTick);

        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> detectionManager.onChunkLoad(level, chunk));
        ClientChunkEvents.CHUNK_UNLOAD.register((_, chunk) -> detectionManager.onChunkUnload(chunk));
        ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register((blockEntity, level) -> detectionManager.onBlockEntityLoad(blockEntity, level));
        ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((blockEntity, _) -> detectionManager.onBlockEntityUnload(blockEntity));

        ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((_, level) -> onLevelChanged(level));
        ClientPlayConnectionEvents.DISCONNECT.register((_, _) -> onDisconnect());
        ClientLifecycleEvents.CLIENT_STOPPING.register(_ -> onStopping());

        LevelRenderEvents.BEFORE_GIZMOS.register(context -> renderManager.onRender(context));
        HudElementRegistry.attachElementAfter(VanillaHudElements.SCOREBOARD, Identifier.fromNamespaceAndPath(HypixelGift.MOD_ID, "hud"), hudManager);
    }

    // ------------------------------------------------------------------ tick

    private void onEndTick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            if (inServer) {
                inServer = false;
                updateNotificationGate.onServerLeft();
            }
            if (currentMapId != null) {
                currentMapId = null;
            }
            detectionManager.reset();
            renderManager.refresh();
            hudManager.refresh();
            return;
        }
        if (!inServer) {
            inServer = true;
            updateNotificationGate.onServerJoined();
        }

        String resolved = MapIdentityResolver.resolve(mc);
        updateMapId(resolved);

        handleKeys(mc);
        detectionManager.tick(mc);
        renderManager.refresh();
        hudManager.refresh();
        deliverStartupMessages(mc);
        deliverUpdateNotification(mc);

        trackerService.onTick();
    }

    private void updateMapId(String newMapId) {
        if (Objects.equals(currentMapId, newMapId)) {
            return;
        }

        String previous = currentMapId;
        currentMapId = newMapId;
        detectionManager.onMapChanged();

        HypixelGift.LOGGER.info("Presents Tracker map changed: {} -> {}", previous, newMapId);
    }

    private void handleKeys(Minecraft mc) {
        while (toggleHudKey != null && toggleHudKey.consumeClick()) {
            toggleHud(mc);
        }

        interactionHandler.tick(mc);
    }

    private void deliverStartupMessages(Minecraft mc) {
        if (startupWarningDelivered || mc.player == null) {
            return;
        }
        startupWarningDelivered = true;
        String startupWarning = trackerService.startupWarning();
        if (startupWarning != null) {
            mc.player.sendSystemMessage(Component.translatable("message.presents_tracker.startup_warning", startupWarning)
                    .withStyle(net.minecraft.ChatFormatting.YELLOW));
        }
    }

    private void deliverUpdateNotification(Minecraft mc) {
        if (mc.player == null) {
            return;
        }
        updateNotificationGate.poll().ifPresent(version -> mc.player.sendSystemMessage(
                Component.translatable("message.presents_tracker.update_available", version, localVersion)
                        .withStyle(net.minecraft.ChatFormatting.YELLOW)));
    }

    private void onLevelChanged(ClientLevel level) {
        detectionManager.onLevelChange();
        // Drop the render/HUD snapshot immediately so boxes of the previous
        // dimension/map are never drawn over the new level.
        currentMapId = null;
        renderManager.refresh();
        hudManager.refresh();
    }

    private void onDisconnect() {
        saveIfDirty();
        inServer = false;
        updateNotificationGate.onServerLeft();
        detectionManager.reset();
        currentMapId = null;
        renderManager.refresh();
        hudManager.refresh();
    }

    private void onStopping() {
        boolean saved = saveIfDirty();
        HypixelGift.LOGGER.info("Presents Tracker stopping ({} record(s), saved={})",
                trackerService.registry().size(), saved);
    }

    // --------------------------------------------------------------- saving

    /**
     * Saves immediately when the registry has unsaved changes.
     */
    public boolean saveIfDirty() {
        return trackerService.saveIfDirty();
    }

    public void toggleHud(Minecraft mc) {
        setHudEnabled(!trackerService.settings().isHudEnabled());
        if (mc != null && mc.player != null) {
            boolean enabled = trackerService.settings().isHudEnabled();
            mc.player.sendOverlayMessage(Component.translatable(
                    enabled ? "message.presents_tracker.hud_on" : "message.presents_tracker.hud_off"));
        }
    }

    // ------------------------------------------------------------- settings

    public void setHudEnabled(boolean enabled) {
        trackerService.setHudEnabled(enabled);
        hudManager.refresh();
    }

    // ------------------------------------------------------------- accessors

    public Minecraft minecraft() {
        return minecraft;
    }

    /**
     * Identifier of the map the player is currently in, or {@code null} when not in a world.
     */
    public String currentMapId() {
        return currentMapId;
    }

    /**
     * Result of a tracking reset: how many records were removed, the archive
     * written before clearing, whether the empty registry was saved and an
     * error message when the archive could not be created.
     */
    public record ResetResult(int removed, Path archive, boolean saved, String error) {
    }
}
