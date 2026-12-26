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

package artzstudio.dev.hypixel_gift.domain.tracking;

import artzstudio.dev.hypixel_gift.domain.model.HeadData;
import artzstudio.dev.hypixel_gift.domain.model.HeadGeometry;
import artzstudio.dev.hypixel_gift.domain.model.HeadState;

import java.util.*;

/**
 * Pure calculations for the collector mode.
 *
 * <p>Only the gifts already confirmed as real ({@link HeadState#FOUND}) and not
 * collected yet are numbered, from {@code 1} to {@code N}, for the current map.
 * The numbering order is deterministic across sessions: earliest found first,
 * then coordinates and id so simultaneously auto-found gifts keep a stable
 * order. The nearest target is computed from the player's position to the
 * centre of each gift box, so the HUD can tell which number to visit first.</p>
 */
public final class CollectorTargets {
    /**
     * Total gifts of the Hypixel 2026 presents event across the whole server.
     */
    public static final int GLOBAL_GIFT_GOAL = 95;
    private static final Comparator<HeadData> ORDER = Comparator
            .comparing(HeadData::foundInstant, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparingInt(HeadData::getX)
            .thenComparingInt(HeadData::getZ)
            .thenComparingInt(HeadData::getY)
            .thenComparing(record -> record.getId() == null ? "" : record.getId());

    private CollectorTargets() {
    }

    /**
     * Numbered pending gifts of one map: every {@code FOUND} record that has not
     * been collected yet, excluding {@code LOCALIZED} and {@code DISCARDED}
     * heads and records of other maps.
     *
     * <p>Numbers are stable: they are the 1-based index in the full confirmed
     * list (collected gifts included), so collecting a gift never renumbers the
     * rest. After collecting #1 the next one is still #2, not #1 again; the
     * displayed numbers may have gaps but each gift keeps its identifier across
     * sessions.</p>
     */
    public static List<Target> numbered(HeadRegistry registry, String mapId) {
        Objects.requireNonNull(registry, "registry");
        if (mapId == null) {
            return List.of();
        }

        List<HeadData> confirmed = new ArrayList<>();
        for (HeadData record : registry.recordsForMap(mapId)) {
            if (record.getState() == HeadState.FOUND) {
                confirmed.add(record);
            }
        }
        confirmed.sort(ORDER);

        List<Target> targets = new ArrayList<>(confirmed.size());
        for (int i = 0; i < confirmed.size(); i++) {
            HeadData record = confirmed.get(i);
            if (!record.isCollected()) {
                targets.add(new Target(i + 1, record));
            }
        }
        return Collections.unmodifiableList(targets);
    }

    /**
     * Total confirmed gifts of a map (collected and pending to collect).
     */
    public static int confirmedCount(HeadRegistry registry, String mapId) {
        Objects.requireNonNull(registry, "registry");
        if (mapId == null) {
            return 0;
        }

        int count = 0;
        for (HeadData record : registry.recordsForMap(mapId)) {
            if (record.getState() == HeadState.FOUND) {
                count++;
            }
        }
        return count;
    }

    /**
     * Confirmed gifts of a map that the player already collected.
     */
    public static int collectedCount(HeadRegistry registry, String mapId) {
        Objects.requireNonNull(registry, "registry");
        if (mapId == null) {
            return 0;
        }

        int count = 0;
        for (HeadData record : registry.recordsForMap(mapId)) {
            if (record.getState() == HeadState.FOUND && record.isCollected()) {
                count++;
            }
        }
        return count;
    }

    /**
     * Confirmed gifts already collected on every map stored in the registry.
     * Read-only: it never changes or removes records, so the progress of old
     * maps keeps counting.
     */
    public static int collectedAll(HeadRegistry registry) {
        Objects.requireNonNull(registry, "registry");

        int count = 0;
        for (HeadData record : registry.allRecords()) {
            if (record.getState() == HeadState.FOUND && record.isCollected()) {
                count++;
            }
        }
        return count;
    }

    /**
     * Nearest pending numbered target from the player position
     * ({@code px, py, pz}); ties are won by the lowest number.
     *
     * @return the nearest target or {@code null} when every confirmed gift of
     * the map is already collected (or there is none)
     */
    public static Nearest nearest(List<Target> targets, double px, double py, double pz) {
        Objects.requireNonNull(targets, "targets");

        Nearest best = null;
        for (Target target : targets) {
            double distance = distanceTo(target.record(), px, py, pz);
            if (best == null || distance < best.distance()
                    || (distance == best.distance() && target.number() < best.number())) {
                best = new Nearest(target.number(), target.record(), distance);
            }
        }
        return best;
    }

    /**
     * Nearest pending numbered target of a map from the given player position.
     */
    public static Nearest nearest(HeadRegistry registry, String mapId, double px, double py, double pz) {
        return nearest(numbered(registry, mapId), px, py, pz);
    }

    /**
     * Centre of the gift's saved 3D box as {@code [x, y, z]}.
     */
    public static double[] center(HeadData record) {
        Objects.requireNonNull(record, "record");
        double[] box = HeadGeometry.normalizeBox(record.getBox(), record.getX(), record.getY(), record.getZ());
        return new double[]{
                (box[0] + box[3]) * 0.5,
                (box[1] + box[4]) * 0.5,
                (box[2] + box[5]) * 0.5
        };
    }

    /**
     * Euclidean distance from a point to the centre of the gift's 3D box.
     */
    public static double distanceTo(HeadData record, double px, double py, double pz) {
        double[] center = center(record);
        double dx = center[0] - px;
        double dy = center[1] - py;
        double dz = center[2] - pz;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public record Target(int number, HeadData record) {
        public Target {
            Objects.requireNonNull(record, "record");
        }
    }

    public record Nearest(int number, HeadData record, double distance) {
        public Nearest {
            Objects.requireNonNull(record, "record");
        }
    }
}
