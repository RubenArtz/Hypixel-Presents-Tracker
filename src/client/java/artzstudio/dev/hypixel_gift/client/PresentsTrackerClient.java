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
import artzstudio.dev.hypixel_gift.tracker.*;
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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Client entrypoint and central coordinator of Hypixel Presents Tracker.
 *
 * <p>Owns the single instances of the registry, persistence, configuration and
 * the render/HUD/detection helpers. Client tick work (map detection, chunk
 * scanning, cache refreshes, autosave, key handling) happens on the client
 * thread; the render thread only ever reads immutable snapshots published by
 * {@link HeadRenderManager} and {@link HudManager}.</p>
 */
public final class PresentsTrackerClient implements ClientModInitializer {
    public static final String CONFIG_DIR_NAME = "presents-tracker";

    private static PresentsTrackerClient instance;

    private final HeadRegistry registry = new HeadRegistry();
    private PersistenceManager persistence;
    private ConfigManager config;
    private GiftSignatures giftSignatures;
    private HeadDetectionManager detectionManager;
    private HeadRenderManager renderManager;
    private HudManager hudManager;
    private HeadInteractionHandler interactionHandler;

    private KeyMapping toggleHudKey;

    private Minecraft minecraft;
    private volatile String currentMapId;
    private String startupWarning;
    private boolean startupWarningDelivered;
    private long lastSavedVersion;
    private int tickCounter;

    public static PresentsTrackerClient get() {
        return instance;
    }

    @Override
    public void onInitializeClient() {
        instance = this;
        minecraft = Minecraft.getInstance();

        Path baseDir = FabricLoader.getInstance().getConfigDir().resolve(CONFIG_DIR_NAME);
        persistence = new PersistenceManager(baseDir);
        config = new ConfigManager(persistence.settingsFile());
        giftSignatures = new GiftSignatures(persistence.giftSignaturesFile());

        List<String> problems = new ArrayList<>();
        String configWarning = config.load();
        if (configWarning != null) {
            problems.add(configWarning);
        }

        String signatureWarning = giftSignatures.load();
        if (signatureWarning != null) {
            problems.add(signatureWarning);
        }

        PersistenceManager.LoadResult loaded = persistence.load();
        if (loaded.hasWarning()) {
            problems.add(loaded.warning());
        }

        int accepted = 0;
        int rejected = 0;
        for (HeadData record : loaded.records()) {
            if (registry.loadRecord(record)) {
                accepted++;
            } else {
                rejected++;
            }
        }
        if (rejected > 0) {
            problems.add(rejected + " duplicate or invalid record(s) ignored");
        }
        long versionAfterLoad = registry.version();

        // On first run (or after recovering a corrupt gift-textures.json), every
        // texture of a head already marked FOUND is a real gift pattern. This
        // migrates records clicked before the file existed without resurrecting a
        // pattern the user removed later from a valid file.
        if (giftSignatures.shouldSeedFromFoundRecords()) {
            boolean learnedExisting = false;
            for (HeadData record : registry.allRecords()) {
                if (record.getState() == HeadState.FOUND && giftSignatures.add(record.getTextureId())) {
                    learnedExisting = true;
                }
            }
            if (learnedExisting && !giftSignatures.save()) {
                HypixelGift.LOGGER.warn("Presents Tracker could not save gift-textures.json while migrating FOUND textures");
            }
        }

        int autoMarkedAtStartup = 0;
        if (config.settings().isGiftSignaturesEnabled()) {
            autoMarkedAtStartup = registry.applyGiftSignatures(giftSignatures, Instant.now());
        }
        lastSavedVersion = versionAfterLoad;
        if (autoMarkedAtStartup > 0 && !saveNow("signatures at startup")) {
            problems.add("could not save presents.json after marking " + autoMarkedAtStartup
                    + " head(s) by texture pattern; autosave will retry");
        }

        if (!problems.isEmpty()) {
            startupWarning = String.join("; ", problems);
            HypixelGift.LOGGER.warn("Presents Tracker startup problems: {}", startupWarning);
        }

        HypixelGift.LOGGER.info("Presents Tracker loaded {} head(s) from {} map(s) in {} ({} gift pattern(s), {} auto-marked by texture)",
                accepted, registry.mapIds().size(), baseDir, giftSignatures.size(), autoMarkedAtStartup);

        renderManager = new HeadRenderManager(registry, this);
        hudManager = new HudManager(registry, this);
        detectionManager = new HeadDetectionManager(registry, this);
        interactionHandler = new HeadInteractionHandler(registry, detectionManager, this);
        renderManager.refresh();
        hudManager.refresh();

        registerKeyMappings();
        registerEvents();
        ResetTrackingCommand.register();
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
            if (currentMapId != null) {
                currentMapId = null;
            }
            detectionManager.reset();
            renderManager.refresh();
            hudManager.refresh();
            return;
        }

        String resolved = MapIdentityResolver.resolve(mc);
        updateMapId(resolved);

        handleKeys(mc);
        detectionManager.tick(mc);
        renderManager.refresh();
        hudManager.refresh();
        deliverStartupMessages(mc);

        tickCounter++;
        if (registry.version() != lastSavedVersion) {
            int interval = Math.max(1, config.settings().getAutosaveIntervalTicks());
            if (tickCounter % interval == 0) {
                saveNow("autosave");
            }
        }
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
        if (startupWarning != null) {
            mc.player.sendSystemMessage(Component.translatable("message.presents_tracker.startup_warning", startupWarning)
                    .withStyle(net.minecraft.ChatFormatting.YELLOW));
        }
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
        detectionManager.reset();
        currentMapId = null;
        renderManager.refresh();
        hudManager.refresh();
    }

    private void onStopping() {
        boolean saved = saveIfDirty();
        HypixelGift.LOGGER.info("Presents Tracker stopping ({} record(s), saved={})", registry.size(), saved);
    }

    // --------------------------------------------------------------- saving

    /**
     * Saves immediately when the registry has unsaved changes.
     */
    public boolean saveIfDirty() {
        if (registry.version() == lastSavedVersion) {
            return true;
        }
        return saveNow("dirty");
    }

    /**
     * Saves all records atomically right now. Safe to call from the client thread.
     */
    public boolean saveNow(String reason) {
        long versionAtSave = registry.version();
        boolean saved = persistence.save(registry.allRecords(), config.settings());
        if (saved) {
            lastSavedVersion = versionAtSave;
            HypixelGift.LOGGER.debug("Presents Tracker saved {} record(s) ({})", registry.size(), reason);
        } else {
            HypixelGift.LOGGER.error("Presents Tracker could not save presents.json ({}); autosave will retry", reason);
        }
        return saved;
    }

    /**
     * Archives {@code presents.json} to {@code backups/} and clears every
     * tracked record of every map (for example when switching accounts). Gift
     * patterns and settings are not touched. Nothing is cleared when the archive
     * cannot be written.
     */
    public ResetResult resetAllTracking() {
        Path archive = null;
        try {
            Path data = persistence.dataFile();
            if (Files.exists(data)) {
                Files.createDirectories(persistence.backupsDir());
                String stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")
                        .withZone(ZoneOffset.UTC).format(Instant.now());
                archive = persistence.backupsDir().resolve("presents-before-reset-" + stamp + ".json");
                Files.copy(data, archive, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            HypixelGift.LOGGER.error("Presents Tracker could not archive presents.json before resetting", exception);
            return new ResetResult(0, null, false, exception.getMessage());
        }

        int removed = registry.size();
        for (String mapId : new ArrayList<>(registry.mapIds())) {
            registry.resetMap(mapId);
        }
        boolean saved = saveNow("reset all tracking");
        return new ResetResult(removed, archive, saved, null);
    }

    public void toggleHud(Minecraft mc) {
        setHudEnabled(!config.settings().isHudEnabled());
        if (mc != null && mc.player != null) {
            boolean enabled = config.settings().isHudEnabled();
            mc.player.sendOverlayMessage(Component.translatable(
                    enabled ? "message.presents_tracker.hud_on" : "message.presents_tracker.hud_off"));
        }
    }

    // ------------------------------------------------------------- settings

    public void setHudEnabled(boolean enabled) {
        config.settings().setHudEnabled(enabled);
        config.save();
        hudManager.refresh();
    }

    public TrackerSettings settings() {
        return config.settings();
    }

    // ------------------------------------------------------------- accessors

    public GiftSignatures giftSignatures() {
        return giftSignatures;
    }

    public HeadInteractionHandler interactionHandler() {
        return interactionHandler;
    }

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
     * Result of {@link #resetAllTracking()}: how many records were removed, the
     * archive written before clearing, whether the empty registry was saved and
     * an error message when the archive could not be created.
     */
    public record ResetResult(int removed, Path archive, boolean saved, String error) {
    }
}
