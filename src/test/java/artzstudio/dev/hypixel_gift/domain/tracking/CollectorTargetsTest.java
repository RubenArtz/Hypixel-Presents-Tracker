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

import artzstudio.dev.hypixel_gift.domain.model.DetectedHead;
import artzstudio.dev.hypixel_gift.domain.model.HeadData;
import artzstudio.dev.hypixel_gift.domain.model.HeadState;
import artzstudio.dev.hypixel_gift.support.TestHeads;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CollectorTargetsTest {
    private static final Instant T0 = Instant.parse("2026-12-21T10:00:00Z");
    private static final Instant T1 = Instant.parse("2026-12-21T10:05:00Z");
    private static final Instant T2 = Instant.parse("2026-12-21T10:10:00Z");

    private HeadRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new HeadRegistry();
    }

    private HeadData confirm(TestHeadsBuilder builder, Instant when) {
        DetectedHead detected = builder.build();
        registry.applyClick(detected, when);
        return registry.findAt(detected.mapId(), detected.x(), detected.y(), detected.z());
    }

    @Test
    @DisplayName("Collector numbering lists only confirmed, uncollected gifts and keeps stable identifiers")
    void numberedFiltersOrdersAndKeepsStableNumbers() {
        HeadData first = confirm(new TestHeadsBuilder(TestHeads.MAP_A, 10, 64, 0, "tex-a"), T0.plusSeconds(10));
        HeadData second = confirm(new TestHeadsBuilder(TestHeads.MAP_A, 2, 64, 0, "tex-a"), T0.plusSeconds(20));
        HeadData third = confirm(new TestHeadsBuilder(TestHeads.MAP_A, 0, 64, 0, "tex-b"), T0.plusSeconds(30));

        // Pending, discarded and other-map heads must never be numbered.
        TestHeads.registerPending(registry, TestHeads.detected(TestHeads.MAP_A, 4, 64, 4), T0);
        DetectedHead discarded = TestHeads.detected(TestHeads.MAP_A, 5, 64, 5);
        registry.applyUnmark(discarded, T0);
        confirm(new TestHeadsBuilder(TestHeads.MAP_B, 0, 64, 0, "tex-c"), T0.plusSeconds(5));

        List<CollectorTargets.Target> targets = CollectorTargets.numbered(registry, TestHeads.MAP_A);
        assertEquals(3, targets.size());
        assertEquals(1, targets.get(0).number());
        assertEquals(first.getId(), targets.get(0).record().getId());
        assertEquals(2, targets.get(1).number());
        assertEquals(second.getId(), targets.get(1).record().getId());
        assertEquals(3, targets.get(2).number());
        assertEquals(third.getId(), targets.get(2).record().getId());
        assertEquals(3, CollectorTargets.confirmedCount(registry, TestHeads.MAP_A));
        assertEquals(0, CollectorTargets.collectedCount(registry, TestHeads.MAP_A));
        assertTrue(CollectorTargets.numbered(registry, "unknown-map").isEmpty());
        assertTrue(CollectorTargets.numbered(registry, null).isEmpty());

        // Collecting #2 hides it without renumbering the rest: #1 and #3 stay.
        DetectedHead secondHead = TestHeads.detected(TestHeads.MAP_A, 2, 64, 0);
        assertEquals(HeadRegistry.CollectOutcome.COLLECTED,
                registry.collect(secondHead, T0.plusSeconds(40)).outcome());
        assertEquals(HeadState.FOUND, second.getState(), "collecting keeps the gift confirmed");
        assertTrue(second.isCollected());
        assertEquals(3, CollectorTargets.confirmedCount(registry, TestHeads.MAP_A));
        assertEquals(1, CollectorTargets.collectedCount(registry, TestHeads.MAP_A));

        List<CollectorTargets.Target> remaining = CollectorTargets.numbered(registry, TestHeads.MAP_A);
        assertEquals(2, remaining.size());
        assertEquals(1, remaining.get(0).number());
        assertEquals(first.getId(), remaining.get(0).record().getId());
        assertEquals(3, remaining.get(1).number(), "the third gift keeps number 3");
        assertEquals(third.getId(), remaining.get(1).record().getId());
        assertFalse(remaining.stream().anyMatch(target -> target.record().getId().equals(second.getId())));
    }

    @Test
    @DisplayName("Same found instant is ordered by coordinates so auto-found batches keep a stable numbering")
    void simultaneousFindsUseCoordinatesAsTieBreaker() {
        DetectedHead east = TestHeads.detected(TestHeads.MAP_A, 10, 64, 0);
        DetectedHead west = TestHeads.detected(TestHeads.MAP_A, -5, 64, 8);
        DetectedHead north = TestHeads.detected(TestHeads.MAP_A, -5, 64, -2);
        registry.registerFromDetection(east, T0, true);
        registry.registerFromDetection(west, T0, true);
        registry.registerFromDetection(north, T0, true);

        List<CollectorTargets.Target> targets = CollectorTargets.numbered(registry, TestHeads.MAP_A);
        assertEquals(3, targets.size());
        assertEquals(north.x(), targets.get(0).record().getX());
        assertEquals(north.z(), targets.get(0).record().getZ());
        assertEquals(west.x(), targets.get(1).record().getX());
        assertEquals(west.z(), targets.get(1).record().getZ());
        assertEquals(east.x(), targets.get(2).record().getX());
        for (int i = 0; i < targets.size(); i++) {
            assertEquals(i + 1, targets.get(i).number());
        }
    }

    @Test
    @DisplayName("Nearest target picks the closest box centre, ties go to the lowest number and none remain when collected")
    void nearestCalculation() {
        HeadData one = confirm(new TestHeadsBuilder(TestHeads.MAP_A, 0, 64, 0, "tex"), T0.plusSeconds(1));
        HeadData two = confirm(new TestHeadsBuilder(TestHeads.MAP_A, 10, 64, 0, "tex"), T0.plusSeconds(2));
        HeadData three = confirm(new TestHeadsBuilder(TestHeads.MAP_A, 20, 64, 0, "tex"), T0.plusSeconds(3));

        CollectorTargets.Nearest nearTwo = CollectorTargets.nearest(registry, TestHeads.MAP_A, 9.0, 64.0, 0.5);
        assertNotNull(nearTwo);
        assertEquals(2, nearTwo.number());
        assertEquals(CollectorTargets.distanceTo(two, 9.0, 64.0, 0.5), nearTwo.distance(), 1e-9);
        assertEquals(Math.sqrt(1.5 * 1.5 + 0.25 * 0.25), nearTwo.distance(), 1e-9);

        CollectorTargets.Nearest nearOne = CollectorTargets.nearest(registry, TestHeads.MAP_A, -100.0, 64.0, 0.5);
        assertNotNull(nearOne);
        assertEquals(1, nearOne.number());
        assertEquals(CollectorTargets.distanceTo(one, -100.0, 64.0, 0.5), nearOne.distance(), 1e-9);

        // Exactly between #2 (x=10.5) and #3 (x=20.5): the tie goes to the lowest number.
        CollectorTargets.Nearest tie = CollectorTargets.nearest(registry, TestHeads.MAP_A, 15.5, 64.25, 0.5);
        assertNotNull(tie);
        assertEquals(2, tie.number());
        assertEquals(CollectorTargets.distanceTo(three, 15.5, 64.25, 0.5), tie.distance(), 1e-9);

        DetectedHead threeHead = TestHeads.detected(TestHeads.MAP_A, 20, 64, 0);
        registry.collect(TestHeads.detected(TestHeads.MAP_A, 0, 64, 0), T0.plusSeconds(4));
        registry.collect(TestHeads.detected(TestHeads.MAP_A, 10, 64, 0), T0.plusSeconds(5));
        registry.collect(threeHead, T0.plusSeconds(6));
        assertNull(CollectorTargets.nearest(registry, TestHeads.MAP_A, 0, 64, 0),
                "when every confirmed gift is collected there is no nearest target");
    }

    @Test
    @DisplayName("Distance is measured to the centre of the saved 3D box, not the block corner")
    void distanceUsesBoxCentre() {
        HeadData record = new HeadData("id", TestHeads.MAP_A, 0, 0, 0, "PLAYER", "tex", null, null,
                new double[]{0.0, 0.0, 0.0, 2.0, 2.0, 2.0}, HeadState.FOUND, T0.toString(), T0.toString());
        assertEquals(5.0, CollectorTargets.distanceTo(record, 4.0, 5.0, 1.0), 1e-9);
        assertEquals(0.0, CollectorTargets.distanceTo(record, 1.0, 1.0, 1.0), 1e-9);
    }

    @Test
    @DisplayName("Global collected count sums FOUND collected gifts across every stored map")
    void globalCollectedCount() {
        assertEquals(95, CollectorTargets.GLOBAL_GIFT_GOAL);
        assertEquals(0, CollectorTargets.collectedAll(registry));

        DetectedHead a = TestHeads.detected(TestHeads.MAP_A, 1, 64, 1);
        DetectedHead b = TestHeads.detected(TestHeads.MAP_B, 2, 64, 2);
        DetectedHead pending = TestHeads.detected(TestHeads.MAP_A, 3, 64, 3);
        registry.applyClick(a, T0);
        registry.applyClick(b, T0);
        registry.collect(a, T1);
        registry.collect(b, T1);
        TestHeads.registerPending(registry, pending, T0);

        assertEquals(2, CollectorTargets.collectedAll(registry));
        assertEquals(1, CollectorTargets.collectedCount(registry, TestHeads.MAP_A));
        assertEquals(1, CollectorTargets.collectedCount(registry, TestHeads.MAP_B));

        registry.applyUnmark(b, T2);
        assertEquals(1, CollectorTargets.collectedAll(registry));
        registry.applyUnmark(a, T2);
        assertEquals(0, CollectorTargets.collectedAll(registry));
        assertEquals(3, registry.size(), "counting never removes records");
    }

    @Test
    @DisplayName("Empty map counts are zero and nearest is null")
    void emptyMap() {
        assertEquals(0, CollectorTargets.confirmedCount(registry, TestHeads.MAP_A));
        assertEquals(0, CollectorTargets.collectedCount(registry, TestHeads.MAP_A));
        assertNull(CollectorTargets.nearest(registry, TestHeads.MAP_A, 0, 0, 0));
        assertEquals(0, CollectorTargets.confirmedCount(registry, null));
    }

    private record TestHeadsBuilder(String mapId, int x, int y, int z, String texture) {
        DetectedHead build() {
            return TestHeads.detected(mapId, x, y, z, "PLAYER", texture, "Gift", "pid");
        }
    }
}
