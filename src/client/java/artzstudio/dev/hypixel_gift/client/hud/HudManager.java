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

package artzstudio.dev.hypixel_gift.client.hud;

import artzstudio.dev.hypixel_gift.app.TrackerService;
import artzstudio.dev.hypixel_gift.domain.tracking.CollectorTargets;
import artzstudio.dev.hypixel_gift.domain.tracking.HeadRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Toggleable HUD panel ("PRESENTS TRACKER") showing the collector progress of
 * the current map. It is attached after a vanilla HUD element through
 * {@code HudElementRegistry.attachElementAfter}, so it inherits the vanilla
 * hide condition (F1) and draws on the HUD layer without touching vanilla
 * widgets.
 *
 * <p>It shows how many confirmed gifts were collected and, based on the
 * player's position, which numbered gift is the nearest one to visit first.</p>
 */
public final class HudManager implements HudElement {
    private static final int BACKGROUND_COLOR = 0x99000000;
    private static final int TITLE_COLOR = 0xFFFFD54A;
    private static final int CONFIRMED_COLOR = 0xFFFFFFFF;
    private static final int PROGRESS_COLOR = 0xFF7CFC9A;
    private static final int PENDING_COLOR = 0xFFD0D0D0;
    private static final int HINT_COLOR = 0xFFB0B0B0;
    private static final int NEAREST_COLOR = 0xFFFFD54A;
    private static final int PANEL_X = 6;
    private static final int PANEL_Y = 6;

    private final HeadRegistry registry;
    private final TrackerService trackerService;
    private final Supplier<String> currentMapIdSupplier;
    private final Supplier<Minecraft> minecraftSupplier;

    private long cachedVersion = Long.MIN_VALUE;
    private String cachedMapId;
    private boolean cachedEnabled;
    private boolean cachedHasPlayer;
    private double cachedPx;
    private double cachedPy;
    private double cachedPz;
    private volatile HudSnapshot snapshot = HudSnapshot.EMPTY;

    public HudManager(HeadRegistry registry, TrackerService trackerService,
                      Supplier<String> currentMapIdSupplier, Supplier<Minecraft> minecraftSupplier) {
        this.registry = registry;
        this.trackerService = trackerService;
        this.currentMapIdSupplier = currentMapIdSupplier;
        this.minecraftSupplier = minecraftSupplier;
    }

    private static void buildCollectorLines(HudSnapshot current, List<Component> lines, List<Integer> colors) {
        int total = current.collectorTotal();
        int collected = current.collectorCollected();
        int pending = Math.max(0, total - collected);
        int progress = total == 0 ? 0 : (int) Math.round(collected * 100.0 / total);
        add(lines, colors, Component.translatable("hud.presents_tracker.collector_confirmed", total),
                CONFIRMED_COLOR);
        add(lines, colors, Component.translatable("hud.presents_tracker.collector_collected", collected, total),
                PROGRESS_COLOR);
        add(lines, colors, Component.translatable("hud.presents_tracker.collector_pending", pending),
                PENDING_COLOR);
        add(lines, colors, Component.translatable("hud.presents_tracker.collector_progress", progress),
                PROGRESS_COLOR);

        int globalGoal = CollectorTargets.GLOBAL_GIFT_GOAL;
        int globalCollected = current.globalCollected();
        int globalProgress = globalGoal == 0 ? 0
                : Math.min(100, (int) Math.round(globalCollected * 100.0 / globalGoal));
        int barSlots = 12;
        int filled = globalGoal == 0 ? 0
                : Math.min(barSlots, (int) Math.round(globalCollected * (double) barSlots / globalGoal));
        String bar = "|".repeat(filled) + " ".repeat(barSlots - filled);
        add(lines, colors, Component.translatable("hud.presents_tracker.global", bar, globalCollected, globalGoal,
                globalProgress), NEAREST_COLOR);

        NearestInfo nearest = current.nearest();
        if (nearest != null) {
            add(lines, colors, Component.translatable("hud.presents_tracker.collector_nearest", nearest.number(),
                    nearest.distance()), NEAREST_COLOR);
            add(lines, colors, Component.translatable("hud.presents_tracker.collector_nearest_coords", nearest.x(),
                    nearest.y(), nearest.z()), CONFIRMED_COLOR);
        } else if (total == 0) {
            add(lines, colors, Component.translatable("hud.presents_tracker.collector_none"), PENDING_COLOR);
        } else {
            add(lines, colors, Component.translatable("hud.presents_tracker.collector_all_done"), PROGRESS_COLOR);
        }
        add(lines, colors, Component.translatable("hud.presents_tracker.collector_hint"), HINT_COLOR);
    }

    private static void add(List<Component> lines, List<Integer> colors, Component line, int color) {
        lines.add(line);
        colors.add(color);
    }

    /**
     * Client thread: recomputes the statistics snapshot when data or the player position changes.
     */
    public void refresh() {
        boolean enabled = trackerService.settings().isHudEnabled();
        String mapId = currentMapIdSupplier.get();
        long version = registry.version();

        Minecraft minecraft = minecraftSupplier.get();
        boolean hasPlayer = minecraft != null && minecraft.player != null;
        double px = hasPlayer ? minecraft.player.getX() : 0.0;
        double py = hasPlayer ? minecraft.player.getY() : 0.0;
        double pz = hasPlayer ? minecraft.player.getZ() : 0.0;

        if (version == cachedVersion && enabled == cachedEnabled
                && Objects.equals(mapId, cachedMapId) && hasPlayer == cachedHasPlayer
                && (!hasPlayer || (Double.compare(px, cachedPx) == 0 && Double.compare(py, cachedPy) == 0
                && Double.compare(pz, cachedPz) == 0))) {
            return;
        }

        cachedVersion = version;
        cachedEnabled = enabled;
        cachedMapId = mapId;
        cachedHasPlayer = hasPlayer;
        cachedPx = px;
        cachedPy = py;
        cachedPz = pz;

        int total = 0;
        int collected = 0;
        NearestInfo nearest = null;
        if (mapId != null) {
            total = CollectorTargets.confirmedCount(registry, mapId);
            collected = CollectorTargets.collectedCount(registry, mapId);
            if (hasPlayer) {
                CollectorTargets.Nearest found = CollectorTargets.nearest(registry, mapId, px, py, pz);
                if (found != null) {
                    nearest = new NearestInfo(found.number(), (int) Math.round(found.distance()),
                            found.record().getX(), found.record().getY(), found.record().getZ());
                }
            }
        }
        int globalCollected = CollectorTargets.collectedAll(registry);

        HudSnapshot next = new HudSnapshot(enabled, total, collected, globalCollected, nearest);
        if (!next.equals(snapshot)) {
            snapshot = next;
        }
    }

    /**
     * Render thread: draws the panel from the immutable snapshot.
     */
    @Override
    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics, @NonNull DeltaTracker deltaTracker) {
        HudSnapshot current = snapshot;
        if (!current.enabled()) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Font font = minecraft.font;
        List<Component> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        Component title = Component.translatable("hud.presents_tracker.title");
        buildCollectorLines(current, lines, colors);

        int lineStep = font.lineHeight + 1;
        int maxWidth = font.width(title);
        for (Component line : lines) {
            maxWidth = Math.max(maxWidth, font.width(line));
        }

        int padding = 4;
        int contentHeight = lineStep + 1 + lineStep * lines.size();
        int left = PANEL_X - padding;
        int top = PANEL_Y - padding;
        int right = PANEL_X + maxWidth + padding;
        int bottom = PANEL_Y + contentHeight + padding - 1;

        graphics.fill(left, top, right, bottom, BACKGROUND_COLOR);

        int textY = PANEL_Y;
        graphics.text(font, title, PANEL_X, textY, TITLE_COLOR, true);
        textY += lineStep + 1;
        for (int i = 0; i < lines.size(); i++) {
            graphics.text(font, lines.get(i), PANEL_X, textY, colors.get(i), true);
            textY += lineStep;
        }
    }

    record NearestInfo(int number, int distance, int x, int y, int z) {
    }

    record HudSnapshot(boolean enabled, int collectorTotal, int collectorCollected, int globalCollected,
                       NearestInfo nearest) {
        static final HudSnapshot EMPTY = new HudSnapshot(false, 0, 0, 0, null);
    }
}
