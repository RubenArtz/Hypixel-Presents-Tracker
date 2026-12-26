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

package artzstudio.dev.hypixel_gift.client.render;

import artzstudio.dev.hypixel_gift.app.TrackerService;
import artzstudio.dev.hypixel_gift.config.TrackerSettings;
import artzstudio.dev.hypixel_gift.domain.model.HeadData;
import artzstudio.dev.hypixel_gift.domain.model.HeadGeometry;
import artzstudio.dev.hypixel_gift.domain.model.HeadState;
import artzstudio.dev.hypixel_gift.domain.tracking.CollectorTargets;
import artzstudio.dev.hypixel_gift.domain.tracking.HeadRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Draws the numbered collector targets of the current map using vanilla
 * gizmos, plus a block GPS arrow in front of the camera.
 *
 * <p>Boxes use the saved world-space coordinates stored in each record, so a
 * gift is drawn even when its block/chunk is not loaded and nothing is searched
 * per frame. Only confirmed gifts not collected yet are drawn, numbered
 * {@code 1..N} above their box. The nearest target from the player position is
 * highlighted in gold with a thicker box and a much bigger number, so it is
 * easy to spot from far away or against bright/white textures.</p>
 *
 * <p>The GPS arrow is a hologram made of small solid cubes placed in the
 * camera plane in front of the player, pointing at the nearest gift. It always
 * stays in the middle of the view (just below the crosshair) and rotates as
 * the player turns, so it can be followed even when the gift is behind.</p>
 *
 * <p>The target list is rebuilt on the client thread only when the registry,
 * the map, the setting or the nearest collector target changes, then published
 * as an immutable snapshot which the render thread reads lock-free.</p>
 *
 * <p>Gizmos with {@code setAlwaysOnTop()} are rendered in the dedicated
 * always-on-top phase, which keeps the boxes, numbers and arrow visible at any
 * distance without z-fighting/flicker against terrain or the sky, and does not
 * alter vanilla rendering.</p>
 */
public final class HeadRenderManager {
    private static final float STROKE_WIDTH = 3.0f;
    private static final float NEAREST_STROKE_WIDTH = 8.0f;
    private static final float LABEL_SCALE = 2.2f;
    private static final float NEAREST_LABEL_SCALE = 4.5f;
    private static final double LABEL_OFFSET = 0.35;
    private static final double NEAREST_LABEL_OFFSET = 0.7;
    private static final int NEAREST_COLOR = 0xFFFFD54A;
    /**
     * Bright cyan instead of white: readable against sky, clouds and white textures.
     */
    private static final int LABEL_COLOR = 0xFF00E5FF;

    // GPS arrow: a hologram of solid cubes in the camera plane.
    private static final double ARROW_DISTANCE = 1.5;
    private static final double ARROW_DROP = 0.08;
    private static final double ARROW_DOT = 0.032;
    private static final double ARROW_HALF = 0.012;
    private static final int ARROW_SHAFT_DOTS = 6;
    private static final int ARROW_HEAD_DOTS = 4;
    private static final int ARROW_COLOR = 0xFFFFD54A;

    private final HeadRegistry registry;
    private final TrackerService trackerService;
    private final Supplier<String> currentMapIdSupplier;
    private final Supplier<Minecraft> minecraftSupplier;

    private long cachedVersion = Long.MIN_VALUE;
    private String cachedMapId;
    private boolean cachedEnabled;
    private String cachedNearestId;
    private int cachedNearestNumber = -1;
    private volatile RenderSnapshot snapshot = RenderSnapshot.EMPTY;

    public HeadRenderManager(HeadRegistry registry, TrackerService trackerService,
                             Supplier<String> currentMapIdSupplier, Supplier<Minecraft> minecraftSupplier) {
        this.registry = registry;
        this.trackerService = trackerService;
        this.currentMapIdSupplier = currentMapIdSupplier;
        this.minecraftSupplier = minecraftSupplier;
    }

    /**
     * Block GPS arrow: solid cubes arranged as a shaft plus a V head in the
     * camera plane, rotated to point at the nearest gift and animated with a
     * flowing alpha wave and a soft bob.
     */
    private static void drawGpsArrow(Vec3 target) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.gameRenderer == null) {
            return;
        }
        Camera camera = minecraft.gameRenderer.mainCamera();
        if (camera == null || !camera.isInitialized()) {
            return;
        }

        Vec3 cameraPos = camera.position();
        Vec3 forward = vec(camera.forwardVector().x(), camera.forwardVector().y(), camera.forwardVector().z());
        Vec3 up = vec(camera.upVector().x(), camera.upVector().y(), camera.upVector().z());
        Vec3 right = vec(-camera.leftVector().x(), -camera.leftVector().y(), -camera.leftVector().z());

        double dx = target.x - cameraPos.x;
        double dz = target.z - cameraPos.z;
        double yaw = Math.toRadians(camera.yRot());
        double forwardX = -Math.sin(yaw);
        double forwardZ = Math.cos(yaw);
        double rightX = -Math.cos(yaw);
        double rightZ = -Math.sin(yaw);
        double angle = Math.atan2(dx * rightX + dz * rightZ, dx * forwardX + dz * forwardZ);

        long time = System.currentTimeMillis();
        double bob = Math.sin(time / 300.0) * 0.01;
        Vec3 center = cameraPos.add(forward.scale(ARROW_DISTANCE)).add(up.scale(-ARROW_DROP + bob));

        double dirX = Math.sin(angle);
        double dirY = Math.cos(angle);

        for (int i = 1; i <= ARROW_SHAFT_DOTS; i++) {
            int alpha = 100 + (int) Math.round(155 * (0.5 + 0.5 * Math.sin(time / 200.0 - i * 0.9)));
            int color = (alpha << 24) | (ARROW_COLOR & 0x00FFFFFF);
            drawCube(center, right, up, dirX * i * ARROW_DOT, dirY * i * ARROW_DOT, color);
        }

        double tipU = dirX * (ARROW_SHAFT_DOTS + 1) * ARROW_DOT;
        double tipV = dirY * (ARROW_SHAFT_DOTS + 1) * ARROW_DOT;
        for (int side = -1; side <= 1; side += 2) {
            double headAngle = side * Math.toRadians(35);
            double cos = Math.cos(headAngle);
            double sin = Math.sin(headAngle);
            // Head lines leave the tip backwards, rotated ±35° from -dir.
            double headX = -dirX * cos + dirY * sin;
            double headY = -dirX * sin - dirY * cos;
            for (int j = 1; j <= ARROW_HEAD_DOTS; j++) {
                drawCube(center, right, up, tipU + headX * j * ARROW_DOT, tipV + headY * j * ARROW_DOT,
                        ARROW_COLOR);
            }
        }
    }

    private static void drawCube(Vec3 center, Vec3 right, Vec3 up, double u, double v, int color) {
        Vec3 pos = center.add(right.scale(u)).add(up.scale(v));
        AABB box = new AABB(pos.x - ARROW_HALF, pos.y - ARROW_HALF, pos.z - ARROW_HALF,
                pos.x + ARROW_HALF, pos.y + ARROW_HALF, pos.z + ARROW_HALF);
        Gizmos.cuboid(box, GizmoStyle.fill(color)).setAlwaysOnTop();
    }

    private static Vec3 vec(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    /**
     * Client thread: rebuilds the immutable render snapshot when something changed.
     */
    public void refresh() {
        TrackerSettings settings = trackerService.settings();
        boolean enabled = settings.isRenderEnabled();
        String mapId = currentMapIdSupplier.get();
        long version = registry.version();

        List<CollectorTargets.Target> targets = List.of();
        String nearestId = null;
        int nearestNumber = -1;
        Vec3 nearestCenter = null;
        if (enabled && mapId != null && !registry.isEmpty()) {
            targets = CollectorTargets.numbered(registry, mapId);
            Minecraft minecraft = minecraftSupplier.get();
            if (minecraft != null && minecraft.player != null) {
                CollectorTargets.Nearest nearest = CollectorTargets.nearest(targets, minecraft.player.getX(),
                        minecraft.player.getY(), minecraft.player.getZ());
                if (nearest != null) {
                    nearestId = nearest.record().getId();
                    nearestNumber = nearest.number();
                    double[] center = CollectorTargets.center(nearest.record());
                    nearestCenter = new Vec3(center[0], center[1], center[2]);
                }
            }
        }

        if (version == cachedVersion && enabled == cachedEnabled && Objects.equals(mapId, cachedMapId)
                && Objects.equals(nearestId, cachedNearestId) && nearestNumber == cachedNearestNumber) {
            return;
        }

        cachedVersion = version;
        cachedEnabled = enabled;
        cachedMapId = mapId;
        cachedNearestId = nearestId;
        cachedNearestNumber = nearestNumber;

        if (!enabled || mapId == null || targets.isEmpty()) {
            snapshot = RenderSnapshot.EMPTY;
            return;
        }

        List<BoxEntry> boxes = new ArrayList<>();
        List<LabelEntry> labels = new ArrayList<>();
        for (CollectorTargets.Target target : targets) {
            HeadData record = target.record();
            double[] box = HeadGeometry.normalizeBox(record.getBox(), record.getX(), record.getY(), record.getZ());
            boolean nearest = target.number() == nearestNumber && Objects.equals(record.getId(), nearestId);
            int color = nearest ? NEAREST_COLOR : HeadState.FOUND.color();
            float strokeWidth = nearest ? NEAREST_STROKE_WIDTH : STROKE_WIDTH;
            boxes.add(new BoxEntry(new AABB(box[0], box[1], box[2], box[3], box[4], box[5]), color, strokeWidth));

            double centerX = (box[0] + box[3]) * 0.5;
            double centerZ = (box[2] + box[5]) * 0.5;
            labels.add(new LabelEntry(new Vec3(centerX, box[4] + (nearest ? NEAREST_LABEL_OFFSET : LABEL_OFFSET), centerZ),
                    Integer.toString(target.number()),
                    nearest ? NEAREST_COLOR : LABEL_COLOR,
                    nearest ? NEAREST_LABEL_SCALE : LABEL_SCALE));
        }

        snapshot = new RenderSnapshot(mapId, nearestCenter, List.copyOf(boxes), List.copyOf(labels));
    }

    /**
     * Render thread (BEFORE_GIZMOS): only reads the volatile snapshot.
     */
    public void onRender(LevelRenderContext context) {
        RenderSnapshot current = snapshot;
        if (current.mapId() == null) {
            return;
        }

        try (Gizmos.TemporaryCollection ignored = context.levelRenderer().collectPerFrameRenderThreadGizmos()) {
            for (BoxEntry entry : current.boxes()) {
                Gizmos.cuboid(entry.box(), GizmoStyle.stroke(entry.color(), entry.strokeWidth())).setAlwaysOnTop();
            }
            for (LabelEntry label : current.labels()) {
                Gizmos.billboardText(label.text(), label.pos(),
                        TextGizmo.Style.forColorAndCentered(label.color()).withScale(label.scale())).setAlwaysOnTop();
            }
            if (current.nearestCenter() != null) {
                drawGpsArrow(current.nearestCenter());
            }
        }
    }

    record BoxEntry(AABB box, int color, float strokeWidth) {
    }

    record LabelEntry(Vec3 pos, String text, int color, float scale) {
    }

    record RenderSnapshot(String mapId, Vec3 nearestCenter, List<BoxEntry> boxes, List<LabelEntry> labels) {
        static final RenderSnapshot EMPTY = new RenderSnapshot(null, null, List.of(), List.of());
    }
}
