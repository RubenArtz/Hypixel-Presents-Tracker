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

import artzstudio.dev.hypixel_gift.domain.identity.HeadIdentifier;
import artzstudio.dev.hypixel_gift.domain.model.*;
import artzstudio.dev.hypixel_gift.domain.tracking.HeadRegistry.ClickOutcome;
import artzstudio.dev.hypixel_gift.domain.tracking.HeadRegistry.ClickResult;
import artzstudio.dev.hypixel_gift.domain.tracking.HeadRegistry.MergeResult;
import artzstudio.dev.hypixel_gift.patterns.GiftSignatures;
import artzstudio.dev.hypixel_gift.support.TestHeads;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HeadRegistryTest {
    private static final Instant T0 = Instant.parse("2026-12-21T10:00:00Z");
    private static final Instant T1 = Instant.parse("2026-12-21T10:05:00Z");
    private static final Instant T2 = Instant.parse("2026-12-21T10:10:00Z");
    private static final Instant T3 = Instant.parse("2026-12-21T10:15:00Z");
    private static final String GIFT_TEXTURE = "d08ce7deba56b726a832b61115ca163361359c30434f7d5e3c3faa6fe4052";

    @TempDir
    Path tempDir;

    private HeadRegistry registry;

    private static HeadData record(String id, String mapId, int x, int y, int z, String headType, String textureId,
                                   HeadState state, String discoveredAt, String foundAt) {
        return new HeadData(id, mapId, x, y, z, headType, textureId, null, null,
                HeadGeometry.fallbackBox(x, y, z), state, discoveredAt, foundAt);
    }

    @BeforeEach
    void setUp() {
        registry = new HeadRegistry();
    }

    @Test
    @DisplayName("State codes and colors: 0 = discarded/hidden, 1 = legacy pending (hidden), 2 = blue")
    void stateCodesAndColors() {
        assertEquals(0, HeadState.CODE_UNMARKED);
        assertEquals(0, HeadState.DISCARDED.code());
        assertEquals(1, HeadState.LOCALIZED.code());
        assertEquals(2, HeadState.FOUND.code());
        assertEquals(0xFFFFFFFF, HeadState.LOCALIZED.color());
        assertEquals(0xFF2E86FF, HeadState.FOUND.color());
        assertFalse(HeadState.LOCALIZED.isVisible());
        assertTrue(HeadState.FOUND.isVisible());
        assertFalse(HeadState.DISCARDED.isVisible());
        assertSame(HeadState.DISCARDED, HeadState.fromCode(0));
        assertSame(HeadState.LOCALIZED, HeadState.fromCode(1));
        assertSame(HeadState.FOUND, HeadState.fromCode(2));
        assertNull(HeadState.fromCode(99));
    }

    @Test
    @DisplayName("Detection does not register plain heads; only matching gift textures are registered automatically")
    void detectionOnlyRegistersGiftPatterns() {
        DetectedHead head = TestHeads.detected(TestHeads.MAP_A, 10, 64, -20);

        assertFalse(registry.registerFromDetection(head, T0, false));
        assertNull(registry.findAt(TestHeads.MAP_A, 10, 64, -20));
        assertEquals(0, registry.size());
        assertEquals(0, registry.version());

        // A matching gift texture is registered directly as FOUND (blue).
        DetectedHead gift = TestHeads.detected(TestHeads.MAP_A, 10, 64, -20, "PLAYER", GIFT_TEXTURE, "Gift", "gid");
        assertTrue(registry.registerFromDetection(gift, T0, true));

        HeadData record = registry.findAt(TestHeads.MAP_A, 10, 64, -20);
        assertNotNull(record);
        assertEquals(HeadIdentifier.uniqueId(TestHeads.MAP_A, 10, 64, -20), record.getId());
        assertEquals(TestHeads.MAP_A, record.getMapId());
        assertEquals(10, record.getX());
        assertEquals(64, record.getY());
        assertEquals(-20, record.getZ());
        assertEquals("PLAYER", record.getHeadType());
        assertEquals(GIFT_TEXTURE, record.getTextureId());
        assertEquals("Gift", record.getProfileName());
        assertEquals("gid", record.getProfileId());
        assertEquals(HeadState.FOUND, record.getState());
        assertEquals(0xFF2E86FF, record.getState().color());
        assertTrue(record.isAutoFound());
        assertEquals(T0.toString(), record.getDiscoveredAt());
        assertEquals(T0.toString(), record.getFoundAt());
        assertArrayEquals(HeadGeometry.fallbackBox(10, 64, -20), record.getBox());
        assertEquals(1, registry.size());
        assertEquals(1, registry.version());
        assertTrue(registry.hasRecordAt(TestHeads.MAP_A, 10, 64, -20));
        assertSame(record, registry.findAt(TestHeads.MAP_A, 10, 64, -20));

        // Detecting the same head again never duplicates it nor bumps the version.
        assertFalse(registry.registerFromDetection(gift, T1, true));
        assertEquals(1, registry.size());
        assertEquals(1, registry.version());
        assertEquals(T0.toString(), record.getDiscoveredAt());
    }

    @Test
    @DisplayName("Re-detecting a registered head refreshes metadata without duplicating or changing state")
    void reDetectionRefreshesMetadata() {
        DetectedHead initial = new DetectedHead(TestHeads.MAP_A, 3, 70, 4, "UNKNOWN", null, null, null,
                HeadGeometry.fallbackBox(3, 70, 4));
        assertTrue(TestHeads.registerPending(registry, initial, T0));
        long versionAfterDetection = registry.version();

        double[] customBox = new double[]{3.25, 70.0, 4.25, 3.75, 70.5, 4.75};
        DetectedHead refined = new DetectedHead(TestHeads.MAP_A, 3, 70, 4, "PLAYER", "texture-hash",
                "Hypixel", "profile-id", customBox);

        assertTrue(registry.registerFromDetection(refined, T1, false));
        assertEquals(1, registry.size());
        assertEquals(versionAfterDetection + 1, registry.version());
        HeadData record = registry.findAt(TestHeads.MAP_A, 3, 70, 4);
        assertEquals("PLAYER", record.getHeadType());
        assertEquals("texture-hash", record.getTextureId());
        assertEquals("Hypixel", record.getProfileName());
        assertEquals("profile-id", record.getProfileId());
        assertArrayEquals(customBox, record.getBox());
        assertEquals(HeadState.LOCALIZED, record.getState(), "re-detection must not change the state");
        assertEquals(T0.toString(), record.getDiscoveredAt(), "re-detection must keep the discovery date");

        assertFalse(registry.registerFromDetection(refined, T2, false), "no change means no version bump");
        assertEquals(versionAfterDetection + 1, registry.version());
        assertEquals(1, registry.size(), "re-detection must never create duplicates");
    }

    @Test
    @DisplayName("Re-detection keeps FOUND blue and DISCARDED hidden while refreshing metadata")
    void reDetectionPreservesFoundAndDiscardedStates() {
        DetectedHead foundHead = TestHeads.detected(TestHeads.MAP_A, 1, 64, 1);
        DetectedHead discardedHead = TestHeads.detected(TestHeads.MAP_A, 2, 64, 2);
        registry.applyClick(foundHead, T1);
        registry.applyUnmark(discardedHead, T0);
        long versionBefore = registry.version();

        double[] boxOne = new double[]{1.2, 64.0, 1.2, 1.7, 64.5, 1.7};
        double[] boxTwo = new double[]{2.2, 64.0, 2.2, 2.7, 64.5, 2.7};
        DetectedHead refinedFound = new DetectedHead(TestHeads.MAP_A, 1, 64, 1, "PLAYER", "skin-new", "Name",
                "profile-new", boxOne);
        DetectedHead refinedDiscarded = new DetectedHead(TestHeads.MAP_A, 2, 64, 2, "PLAYER", "skin-new", "Name",
                "profile-new", boxTwo);

        assertTrue(registry.registerFromDetection(refinedFound, T2, false));
        assertTrue(registry.registerFromDetection(refinedDiscarded, T2, false));
        assertEquals(versionBefore + 2, registry.version());
        assertEquals(2, registry.size());

        HeadData foundRecord = registry.findAt(TestHeads.MAP_A, 1, 64, 1);
        assertEquals(HeadState.FOUND, foundRecord.getState());
        assertEquals(T1.toString(), foundRecord.getFoundAt());
        assertEquals("skin-new", foundRecord.getTextureId());
        assertArrayEquals(boxOne, foundRecord.getBox());

        HeadData discardedRecord = registry.findAt(TestHeads.MAP_A, 2, 64, 2);
        assertEquals(HeadState.DISCARDED, discardedRecord.getState());
        assertNull(discardedRecord.getFoundAt());
        assertEquals("skin-new", discardedRecord.getTextureId());
        assertArrayEquals(boxTwo, discardedRecord.getBox());
    }

    @Test
    @DisplayName("Left-clicking a legacy pending head marks it as a real gift (FOUND, blue box)")
    void leftClickMarksLocalizedHeadAsRealGift() {
        DetectedHead head = TestHeads.detected(TestHeads.MAP_A, 10, 64, -20);
        TestHeads.registerPending(registry, head, T0);
        long versionBefore = registry.version();

        ClickResult result = registry.applyClick(head, T1);

        assertEquals(ClickOutcome.FOUND, result.outcome());
        assertSame(registry.findAt(TestHeads.MAP_A, 10, 64, -20), result.record(),
                "the click must update the existing record, not create one");
        assertEquals(1, registry.size());
        assertEquals(HeadState.FOUND, result.record().getState());
        assertEquals(0xFF2E86FF, result.record().getState().color());
        assertEquals(T0.toString(), result.record().getDiscoveredAt());
        assertEquals(T1.toString(), result.record().getFoundAt());
        assertEquals(versionBefore + 1, registry.version());
    }

    @Test
    @DisplayName("Further clicks keep a FOUND head found and never duplicate it")
    void furtherClicksKeepFoundHeadFoundAndNeverDuplicate() {
        DetectedHead head = TestHeads.detected(TestHeads.MAP_A, 10, 64, -20);
        registry.applyClick(head, T1);
        long versionAfterFound = registry.version();

        ClickResult third = registry.applyClick(head, T2);
        ClickResult fourth = registry.applyClick(head, T2.plusSeconds(60));

        assertEquals(ClickOutcome.ALREADY_FOUND, third.outcome());
        assertEquals(ClickOutcome.ALREADY_FOUND, fourth.outcome());
        assertEquals(1, registry.size());
        assertEquals(HeadState.FOUND, third.record().getState());
        assertEquals(T1.toString(), third.record().getFoundAt());
        assertEquals(versionAfterFound, registry.version());
    }

    @Test
    @DisplayName("Clicking a head that was not detected yet stores it directly as FOUND")
    void clickOnUnknownHeadCreatesFoundDirectly() {
        DetectedHead head = TestHeads.detected(TestHeads.MAP_A, 15, 64, 3);

        ClickResult result = registry.applyClick(head, T0);

        assertEquals(ClickOutcome.FOUND, result.outcome());
        assertEquals(HeadState.FOUND, result.record().getState());
        assertEquals(T0.toString(), result.record().getDiscoveredAt());
        assertEquals(T0.toString(), result.record().getFoundAt());
        assertEquals(1, registry.size());
        assertEquals(1, registry.version());
    }

    @Test
    @DisplayName("Clicking a discarded head upgrades it to FOUND without creating a duplicate")
    void clickUpgradesDiscardedHeadToFound() {
        DetectedHead head = TestHeads.detected(TestHeads.MAP_A, 11, 64, 4);
        TestHeads.registerPending(registry, head, T0);
        assertEquals(ClickOutcome.DISCARDED, registry.applyUnmark(head, T1).outcome());
        long versionBefore = registry.version();

        ClickResult result = registry.applyClick(head, T2);

        assertEquals(ClickOutcome.FOUND, result.outcome());
        assertEquals(1, registry.size());
        assertEquals(HeadState.FOUND, result.record().getState());
        assertEquals(T0.toString(), result.record().getDiscoveredAt());
        assertEquals(T2.toString(), result.record().getFoundAt());
        assertEquals(versionBefore + 1, registry.version());
    }

    @Test
    @DisplayName("Discard toggles between hidden (DISCARDED) and pending (LOCALIZED) and works on unknown heads")
    void discardTogglesBetweenHiddenAndPending() {
        DetectedHead head = TestHeads.detected(TestHeads.MAP_A, 7, 70, 9);
        TestHeads.registerPending(registry, head, T0);
        long versionBefore = registry.version();

        ClickResult discarded = registry.applyUnmark(head, T1);
        assertEquals(ClickOutcome.DISCARDED, discarded.outcome());
        assertEquals(HeadState.DISCARDED, discarded.record().getState());
        assertNull(discarded.record().getFoundAt());
        assertEquals(T0.toString(), discarded.record().getDiscoveredAt());
        assertEquals(1, registry.size());
        assertEquals(versionBefore + 1, registry.version());

        ClickResult restored = registry.applyUnmark(head, T2);
        assertEquals(ClickOutcome.RESTORED, restored.outcome());
        assertEquals(HeadState.LOCALIZED, restored.record().getState());
        assertEquals(0xFFFFFFFF, restored.record().getState().color());
        assertNull(restored.record().getFoundAt());
        assertSame(discarded.record(), restored.record());
        assertEquals(1, registry.size());
        assertEquals(versionBefore + 2, registry.version());

        // Unknown head: stored directly as DISCARDED so auto-detection will not show it.
        ClickResult direct = registry.applyUnmark(TestHeads.detected(TestHeads.MAP_A, 8, 70, 9), T2);
        assertEquals(ClickOutcome.DISCARDED, direct.outcome());
        assertEquals(HeadState.DISCARDED, direct.record().getState());
        assertEquals(T2.toString(), direct.record().getDiscoveredAt());
        assertNull(direct.record().getFoundAt());
        assertEquals(2, registry.size());

        // Unmarking a FOUND gift hides it; restoring brings it back as pending (hidden), not blue.
        DetectedHead gift = TestHeads.detected(TestHeads.MAP_A, 9, 70, 9);
        TestHeads.registerPending(registry, gift, T0);
        registry.applyClick(gift, T1);
        ClickResult undoFound = registry.applyUnmark(gift, T2);
        assertEquals(ClickOutcome.DISCARDED, undoFound.outcome());
        assertEquals(HeadState.DISCARDED, undoFound.record().getState());
        assertNull(undoFound.record().getFoundAt());

        ClickResult restoreGift = registry.applyUnmark(gift, T2);
        assertEquals(ClickOutcome.RESTORED, restoreGift.outcome());
        assertEquals(HeadState.LOCALIZED, restoreGift.record().getState());
        assertNull(restoreGift.record().getFoundAt());
        assertEquals(3, registry.size());
    }

    @Test
    @DisplayName("Clicking a registered head with fresh detection data keeps its identity and updates metadata")
    void clickUsesExistingRecordForSameMapAndPosition() {
        TestHeads.registerPending(registry, TestHeads.detected(TestHeads.MAP_A, 5, 65, 5), T0);
        String id = registry.findAt(TestHeads.MAP_A, 5, 65, 5).getId();

        DetectedHead updated = new DetectedHead(TestHeads.MAP_A, 5, 65, 5, "PLAYER", "new-skin", "OtherName",
                "other-profile", new double[]{5.25, 65.0, 5.25, 5.75, 65.5, 5.75});
        ClickResult second = registry.applyClick(updated, T1);

        assertEquals(ClickOutcome.FOUND, second.outcome());
        assertEquals(1, registry.size());
        assertEquals(id, second.record().getId());
        assertEquals("new-skin", second.record().getTextureId());
        assertEquals("OtherName", second.record().getProfileName());
        assertEquals("other-profile", second.record().getProfileId());
        assertArrayEquals(updated.box(), second.record().getBox());
    }

    @Test
    @DisplayName("The same coordinates on different maps are different heads")
    void sameCoordinatesOnDifferentMapsAreIndependent() {
        assertTrue(TestHeads.registerPending(registry, TestHeads.detected(TestHeads.MAP_A, 0, 64, 0), T0));
        assertTrue(TestHeads.registerPending(registry, TestHeads.detected(TestHeads.MAP_B, 0, 64, 0), T1));

        HeadData a = registry.findAt(TestHeads.MAP_A, 0, 64, 0);
        HeadData b = registry.findAt(TestHeads.MAP_B, 0, 64, 0);
        assertNotEquals(a.getId(), b.getId());
        assertEquals(2, registry.size());
        assertEquals(HeadState.LOCALIZED, a.getState());
        assertEquals(HeadState.LOCALIZED, b.getState());

        registry.applyClick(TestHeads.detected(TestHeads.MAP_B, 0, 64, 0), T2);
        assertEquals(HeadStats.EMPTY, registry.statsForMap(TestHeads.MAP_A));
        assertEquals(HeadStats.of(1, 1), registry.statsForMap(TestHeads.MAP_B));
        assertEquals(HeadStats.of(1, 1), registry.statsForAllMaps());
    }

    @Test
    @DisplayName("Resetting a map removes only that map's records")
    void resetMapOnlyTouchesThatMap() {
        TestHeads.registerPending(registry, TestHeads.detected(TestHeads.MAP_A, 1, 64, 1), T0);
        TestHeads.registerPending(registry, TestHeads.detected(TestHeads.MAP_A, 2, 64, 2), T0);
        TestHeads.registerPending(registry, TestHeads.detected(TestHeads.MAP_B, 1, 64, 1), T0);
        registry.applyClick(TestHeads.detected(TestHeads.MAP_A, 1, 64, 1), T1);
        registry.applyUnmark(TestHeads.detected(TestHeads.MAP_A, 2, 64, 2), T1);
        long before = registry.version();

        int removed = registry.resetMap(TestHeads.MAP_A);

        assertEquals(2, removed, "reset removes every record of the map, including discarded ones");
        assertEquals(1, registry.size());
        assertEquals(0, registry.statsForMap(TestHeads.MAP_A).localized());
        assertEquals(HeadStats.EMPTY, registry.statsForMap(TestHeads.MAP_B));
        assertEquals(List.of(TestHeads.MAP_B), registry.mapIds());
        assertEquals(before + 1, registry.version());
        assertEquals(0, registry.resetMap(TestHeads.MAP_A));
        assertEquals(0, registry.resetMap(null));
        assertEquals(0, registry.resetMap("unknown-map"));
    }

    @Test
    @DisplayName("HUD statistics count only confirmed gifts; legacy pending and discarded heads are excluded")
    void statisticsIgnoreHiddenHeads() {
        assertEquals(HeadStats.EMPTY, registry.statsForMap(TestHeads.MAP_A));
        assertEquals(0, HeadStats.EMPTY.progressPercent());

        // Plain detection registers nothing.
        assertFalse(registry.registerFromDetection(TestHeads.detected(TestHeads.MAP_A, 0, 64, 0), T0, false));
        assertEquals(HeadStats.EMPTY, registry.statsForMap(TestHeads.MAP_A));

        // Confirmed gifts are counted with full progress.
        registry.applyClick(TestHeads.detected(TestHeads.MAP_A, 0, 64, 0), T1);
        assertEquals(new HeadStats(1, 1, 0, 100), registry.statsForMap(TestHeads.MAP_A));

        registry.applyClick(TestHeads.detected(TestHeads.MAP_A, 2, 64, 0), T2);
        assertEquals(new HeadStats(2, 2, 0, 100), registry.statsForMap(TestHeads.MAP_A));

        // A legacy pending record stays stored but is not counted.
        assertTrue(TestHeads.registerPending(registry, TestHeads.detected(TestHeads.MAP_A, 1, 64, 0), T0));
        assertEquals(new HeadStats(2, 2, 0, 100), registry.statsForMap(TestHeads.MAP_A));

        // Discarding a found gift hides it; restoring it as pending keeps it hidden.
        registry.applyUnmark(TestHeads.detected(TestHeads.MAP_A, 0, 64, 0), T2);
        assertEquals(new HeadStats(1, 1, 0, 100), registry.statsForMap(TestHeads.MAP_A));
        registry.applyUnmark(TestHeads.detected(TestHeads.MAP_A, 0, 64, 0), T2);
        assertEquals(new HeadStats(1, 1, 0, 100), registry.statsForMap(TestHeads.MAP_A));

        // A map with only hidden heads contributes nothing to the global stats.
        registry.applyUnmark(TestHeads.detected(TestHeads.MAP_B, 0, 64, 0), T0);
        assertEquals(HeadStats.EMPTY, registry.statsForMap(TestHeads.MAP_B));
        assertEquals(new HeadStats(1, 1, 0, 100), registry.statsForAllMaps());
    }

    @Test
    @DisplayName("Import merges by map+position, never downgrades FOUND, keeps local discards and fills metadata")
    void mergeImport() {
        DetectedHead localizedHead = new DetectedHead(TestHeads.MAP_A, 1, 64, 1, "UNKNOWN", null, null, null,
                HeadGeometry.fallbackBox(1, 64, 1));
        TestHeads.registerPending(registry, localizedHead, T0);
        HeadData foundHead = registry.applyClick(TestHeads.detected(TestHeads.MAP_A, 2, 64, 2), T1).record();
        DetectedHead discardedHead = new DetectedHead(TestHeads.MAP_A, 3, 64, 3, "UNKNOWN", null, null, null,
                HeadGeometry.fallbackBox(3, 64, 3));
        registry.applyUnmark(discardedHead, T1);

        List<HeadData> incoming = new ArrayList<>();
        // Same position as the existing FOUND head, but LOCALIZED in the import: must stay FOUND.
        incoming.add(record(HeadIdentifier.uniqueId(TestHeads.MAP_A, 2, 64, 2), TestHeads.MAP_A, 2, 64, 2,
                "PLAYER", "other-skin", HeadState.LOCALIZED, T0.toString(), null));
        // Same position as the existing LOCALIZED head, but FOUND in the import: must upgrade.
        incoming.add(record("different-id", TestHeads.MAP_A, 1, 64, 1, "PLAYER", "texture-from-import",
                HeadState.FOUND, "2026-12-20T08:00:00Z", T0.toString()));
        // Same position as the existing DISCARDED head, but LOCALIZED in the import: must stay discarded.
        incoming.add(record(HeadIdentifier.uniqueId(TestHeads.MAP_A, 3, 64, 3), TestHeads.MAP_A, 3, 64, 3,
                "PLAYER", "skin-c", HeadState.LOCALIZED, T0.toString(), null));
        // Brand new head on another map, followed by a FOUND duplicate inside the same import.
        incoming.add(record(HeadIdentifier.uniqueId(TestHeads.MAP_B, 7, 80, 7), TestHeads.MAP_B, 7, 80, 7,
                "PLAYER", "skin-b", HeadState.LOCALIZED, T0.toString(), null));
        incoming.add(record("another-id", TestHeads.MAP_B, 7, 80, 7, "PLAYER", "skin-b2", HeadState.FOUND,
                T0.toString(), T1.toString()));
        // Brand new head that was already discarded in the imported file.
        incoming.add(record(HeadIdentifier.uniqueId(TestHeads.MAP_B, 8, 80, 8), TestHeads.MAP_B, 8, 80, 8,
                "PLAYER", "skin-d", HeadState.DISCARDED, T0.toString(), null));
        // Invalid record.
        incoming.add(record(null, TestHeads.MAP_B, 9, 9, 9, "PLAYER", null, null, T0.toString(), null));

        long before = registry.version();
        MergeResult result = registry.mergeRecords(incoming, T2);

        assertEquals(2, result.added());
        assertEquals(4, result.updated());
        assertEquals(1, result.skipped());
        assertEquals(6, result.changed());
        assertEquals(before + 1, registry.version());
        assertEquals(5, registry.size(), "import must never create duplicates");

        assertEquals(HeadState.FOUND, foundHead.getState());
        assertEquals(T1.toString(), foundHead.getFoundAt());

        HeadData upgraded = registry.findAt(TestHeads.MAP_A, 1, 64, 1);
        assertEquals(HeadState.FOUND, upgraded.getState());
        assertEquals(T0.toString(), upgraded.getFoundAt());
        assertEquals("2026-12-20T08:00:00Z", upgraded.getDiscoveredAt(), "earliest discovery date wins");
        assertEquals("PLAYER", upgraded.getHeadType());
        assertEquals("texture-from-import", upgraded.getTextureId());

        HeadData stillDiscarded = registry.findAt(TestHeads.MAP_A, 3, 64, 3);
        assertEquals(HeadState.DISCARDED, stillDiscarded.getState(),
                "a LOCALIZED copy in an import cannot resurrect a discarded head");
        assertNull(stillDiscarded.getFoundAt());
        assertEquals("skin-c", stillDiscarded.getTextureId(), "missing metadata is still filled");

        HeadData newHead = registry.findAt(TestHeads.MAP_B, 7, 80, 7);
        assertNotNull(newHead);
        assertEquals(HeadIdentifier.uniqueId(TestHeads.MAP_B, 7, 80, 7), newHead.getId());
        assertEquals(HeadState.FOUND, newHead.getState(), "a FOUND duplicate inside the import upgrades the added record");
        assertEquals("skin-b", newHead.getTextureId(), "already known metadata is never overwritten by import");
        assertEquals(T1.toString(), newHead.getFoundAt());

        HeadData importedDiscarded = registry.findAt(TestHeads.MAP_B, 8, 80, 8);
        assertNotNull(importedDiscarded);
        assertEquals(HeadState.DISCARDED, importedDiscarded.getState());

        assertEquals(HeadStats.of(2, 2), registry.statsForMap(TestHeads.MAP_A));
        assertEquals(HeadStats.of(1, 1), registry.statsForMap(TestHeads.MAP_B));

        // Importing the same file again changes nothing structurally.
        MergeResult again = registry.mergeRecords(incoming, T2);
        assertEquals(0, again.added());
        assertEquals(6, again.updated());
        assertEquals(1, again.skipped());
        assertEquals(5, registry.size());
    }

    @Test
    @DisplayName("Import re-keys a colliding id at a different position instead of dropping the head")
    void mergeRekeysCollidingId() {
        TestHeads.registerPending(registry, TestHeads.detected(TestHeads.MAP_A, 1, 64, 1), T0);
        String existingId = registry.findAt(TestHeads.MAP_A, 1, 64, 1).getId();

        HeadData collision = record(existingId, TestHeads.MAP_A, 50, 64, 50, "PLAYER", "skin", HeadState.LOCALIZED,
                T0.toString(), null);
        MergeResult result = registry.mergeRecords(List.of(collision), T1);

        assertEquals(1, result.added());
        HeadData added = registry.findAt(TestHeads.MAP_A, 50, 64, 50);
        assertNotNull(added);
        assertNotEquals(existingId, added.getId());
        assertEquals(HeadIdentifier.uniqueId(TestHeads.MAP_A, 50, 64, 50), added.getId());
    }

    @Test
    @DisplayName("Loading records rejects invalid data and duplicate positions and accepts discarded records")
    void loadRecordsValidation() {
        assertFalse(registry.loadRecord(null));
        assertFalse(registry.loadRecord(record(null, TestHeads.MAP_A, 0, 0, 0, "PLAYER", null, HeadState.LOCALIZED, T0.toString(), null)));
        assertFalse(registry.loadRecord(record("id", TestHeads.MAP_A, 0, 0, 0, "PLAYER", null, null, T0.toString(), null)));
        assertFalse(registry.loadRecord(record("id", TestHeads.MAP_A, 0, 0, 0, "PLAYER", null, HeadState.LOCALIZED, "not-a-date", null)));
        assertFalse(registry.loadRecord(record("id", TestHeads.MAP_A, 0, 0, 0, "PLAYER", null, HeadState.FOUND, T0.toString(), "bad")));

        HeadData valid = record("custom-id", TestHeads.MAP_A, 0, 0, 0, "PLAYER", " ", HeadState.LOCALIZED, T0.toString(), " ");
        assertTrue(registry.loadRecord(valid));
        assertNull(registry.getById("custom-id").getTextureId(), "sanitize clears blank metadata");
        assertNull(registry.getById("custom-id").getFoundAt());
        assertArrayEquals(HeadGeometry.fallbackBox(0, 0, 0), registry.getById("custom-id").getBox());

        assertFalse(registry.loadRecord(record("other-id", TestHeads.MAP_A, 0, 0, 0, "PLAYER", null, HeadState.LOCALIZED, T0.toString(), null)),
                "same map+position is a duplicate even with a different id");
        assertEquals(1, registry.size());

        HeadData discarded = record("discarded-id", TestHeads.MAP_A, 5, 64, 5, "PLAYER", null, HeadState.DISCARDED,
                T0.toString(), T1.toString());
        assertTrue(registry.loadRecord(discarded));
        assertEquals(HeadState.DISCARDED, registry.findAt(TestHeads.MAP_A, 5, 64, 5).getState());
        assertNull(registry.findAt(TestHeads.MAP_A, 5, 64, 5).getFoundAt(),
                "sanitize clears foundAt on non-FOUND states");
        assertEquals(2, registry.size());
    }

    // ------------------------------------------------------- collector mode

    @Test
    @DisplayName("Records and map listings are ordered and safe to iterate")
    void orderingAndViews() {
        TestHeads.registerPending(registry, TestHeads.detected(TestHeads.MAP_B, 2, 64, 2), T0);
        TestHeads.registerPending(registry, TestHeads.detected(TestHeads.MAP_A, 3, 64, 3), T0);
        TestHeads.registerPending(registry, TestHeads.detected(TestHeads.MAP_A, 1, 64, 1), T0);

        assertEquals(List.of(TestHeads.MAP_B, TestHeads.MAP_A), registry.mapIds(), "map ids are sorted alphabetically");
        List<HeadData> mapA = registry.recordsForMap(TestHeads.MAP_A);
        assertEquals(2, mapA.size());
        assertEquals(3, mapA.get(0).getX());
        assertEquals(1, mapA.get(1).getX());
        assertEquals(3, registry.allRecords().size());
        assertThrows(UnsupportedOperationException.class, () -> registry.allRecords().clear());
        assertThrows(UnsupportedOperationException.class, () -> registry.recordsForMap(TestHeads.MAP_A).clear());
        assertTrue(registry.removeRecord(registry.findAt(TestHeads.MAP_A, 3, 64, 3).getId()));
        assertFalse(registry.removeRecord("missing"));
        assertEquals(2, registry.size());
    }

    @Test
    @DisplayName("Collector mode: left click collects only confirmed gifts, restores them and never confirms pending heads")
    void collectorCollectAndRestore() {
        DetectedHead pending = TestHeads.detected(TestHeads.MAP_A, 1, 64, 1);
        DetectedHead unknown = TestHeads.detected(TestHeads.MAP_A, 9, 64, 9);
        DetectedHead gift = TestHeads.detected(TestHeads.MAP_A, 2, 64, 2);
        TestHeads.registerPending(registry, pending, T0);
        registry.applyClick(gift, T1);
        long versionBefore = registry.version();

        // Pending and unknown heads are never confirmed by the collector.
        HeadRegistry.CollectResult pendingResult = registry.markCollected(pending, T2);
        assertEquals(HeadRegistry.CollectOutcome.NOT_CONFIRMED, pendingResult.outcome());
        assertEquals(HeadState.LOCALIZED, pendingResult.record().getState());
        assertFalse(pendingResult.record().isCollected());
        assertEquals(HeadRegistry.CollectOutcome.NOT_CONFIRMED, registry.collect(unknown, T2).outcome());
        assertNull(registry.findAt(TestHeads.MAP_A, 9, 64, 9));
        assertEquals(versionBefore, registry.version());
        assertEquals(2, registry.size());

        // Confirmed gift: collected without losing FOUND/foundAt and without changing HUD stats.
        HeadData record = registry.findAt(TestHeads.MAP_A, 2, 64, 2);
        HeadRegistry.CollectResult collected = registry.collect(gift, T2);
        assertEquals(HeadRegistry.CollectOutcome.COLLECTED, collected.outcome());
        assertEquals(HeadState.FOUND, record.getState());
        assertEquals(T1.toString(), record.getFoundAt());
        assertTrue(record.isCollected());
        assertEquals(T2.toString(), record.getCollectedAt());
        assertEquals(HeadStats.of(1, 1), registry.statsForMap(TestHeads.MAP_A));
        assertEquals(versionBefore + 1, registry.version());

        // A second click is idempotent and does not bump the version.
        HeadRegistry.CollectResult again = registry.collect(gift, T2.plusSeconds(5));
        assertEquals(HeadRegistry.CollectOutcome.ALREADY_COLLECTED, again.outcome());
        assertEquals(T2.toString(), record.getCollectedAt());
        assertEquals(versionBefore + 1, registry.version());

        // Discarding a collected gift clears its collection data; restoring keeps it cleared.
        registry.collect(gift, T2.plusSeconds(25));
        assertTrue(record.isCollected());
        ClickResult discard = registry.applyUnmark(gift, T2.plusSeconds(30), false);
        assertEquals(ClickOutcome.DISCARDED, discard.outcome());
        assertFalse(record.isCollected());
        assertNull(record.getCollectedAt());
        ClickResult restore = registry.applyUnmark(gift, T2.plusSeconds(35), false);
        assertEquals(ClickOutcome.RESTORED, restore.outcome());
        assertFalse(record.isCollected());
        assertNull(record.getCollectedAt());
    }

    @Test
    @DisplayName("Collector mode interacts with gift patterns and sanitizes collection data outside FOUND")
    void collectorWithGiftPatternsAndSanitize() {
        DetectedHead autoGift = TestHeads.detected(TestHeads.MAP_A, 1, 64, 1, "PLAYER", GIFT_TEXTURE, "Gift", "pid");
        registry.registerFromDetection(autoGift, T0, true);
        HeadData record = registry.findAt(TestHeads.MAP_A, 1, 64, 1);
        assertTrue(record.isAutoFound());

        assertEquals(HeadRegistry.CollectOutcome.COLLECTED, registry.collect(autoGift, T1).outcome());
        assertTrue(record.isCollected());
        assertTrue(record.isAutoFound());

        // Clicking confirms provenance manually but does not uncollect the gift.
        ClickResult confirmed = registry.applyClick(autoGift, T2);
        assertEquals(ClickOutcome.ALREADY_FOUND, confirmed.outcome());
        assertFalse(record.isAutoFound());
        assertTrue(record.isCollected());

        // Removing a pattern reverts auto-found heads to pending and clears collection data.
        DetectedHead otherAuto = TestHeads.detected(TestHeads.MAP_A, 2, 64, 2, "PLAYER", GIFT_TEXTURE, "Gift", "pid");
        registry.registerFromDetection(otherAuto, T0, true);
        HeadData otherRecord = registry.findAt(TestHeads.MAP_A, 2, 64, 2);
        registry.collect(otherAuto, T3);
        assertTrue(otherRecord.isCollected());
        assertEquals(1, registry.revertAutoFound(GIFT_TEXTURE));
        assertEquals(HeadState.LOCALIZED, otherRecord.getState());
        assertFalse(otherRecord.isAutoFound());
        assertFalse(otherRecord.isCollected());
        assertNull(otherRecord.getCollectedAt());

        HeadData dirtyPending = new HeadData("dirty", TestHeads.MAP_A, 3, 64, 3, "PLAYER", "tex", null, null,
                HeadGeometry.fallbackBox(3, 64, 3), HeadState.LOCALIZED, T0.toString(), null, false, true,
                T1.toString());
        dirtyPending.sanitize();
        assertFalse(dirtyPending.isCollected());
        assertNull(dirtyPending.getCollectedAt());

        HeadData dirtyDiscarded = new HeadData("dirty2", TestHeads.MAP_A, 4, 64, 4, "PLAYER", "tex", null, null,
                HeadGeometry.fallbackBox(4, 64, 4), HeadState.DISCARDED, T0.toString(), T1.toString(), true, true,
                T1.toString());
        dirtyDiscarded.sanitize();
        assertFalse(dirtyDiscarded.isCollected());
        assertNull(dirtyDiscarded.getCollectedAt());

        HeadData uncollected = new HeadData("dirty3", TestHeads.MAP_A, 5, 64, 5, "PLAYER", "tex", null, null,
                HeadGeometry.fallbackBox(5, 64, 5), HeadState.FOUND, T0.toString(), T0.toString(), false, false,
                T1.toString());
        uncollected.sanitize();
        assertFalse(uncollected.isCollected());
        assertNull(uncollected.getCollectedAt(), "collectedAt without collected is cleared");
    }

    @Test
    @DisplayName("Import merges collected progress as sticky and keeps the earliest collected date")
    void collectedMerge() {
        DetectedHead local = TestHeads.detected(TestHeads.MAP_A, 1, 64, 1);
        registry.applyClick(local, T1);
        DetectedHead localCollected = TestHeads.detected(TestHeads.MAP_A, 2, 64, 2);
        registry.applyClick(localCollected, T1);
        registry.collect(localCollected, T2);
        HeadData localCollectedRecord = registry.findAt(TestHeads.MAP_A, 2, 64, 2);

        HeadData importedCollected = new HeadData("imp-collected", TestHeads.MAP_A, 1, 64, 1, "PLAYER", "tex", "A",
                "a", HeadGeometry.fallbackBox(1, 64, 1), HeadState.FOUND, T0.toString(), T1.toString(), false, true,
                T3.toString());
        HeadData importedNotCollected = new HeadData("imp-pending", TestHeads.MAP_A, 2, 64, 2, "PLAYER", "tex", "B",
                "b", HeadGeometry.fallbackBox(2, 64, 2), HeadState.FOUND, T0.toString(), T1.toString(), false, false,
                null);
        HeadData importedNewCollected = new HeadData("imp-new", TestHeads.MAP_A, 3, 64, 3, "PLAYER", "tex", "C", "c",
                HeadGeometry.fallbackBox(3, 64, 3), HeadState.FOUND, T0.toString(), T1.toString(), false, true,
                T1.toString());
        HeadData importedOlderCollected = new HeadData("imp-older", TestHeads.MAP_A, 2, 64, 2, "PLAYER", "tex", "B",
                "b", HeadGeometry.fallbackBox(2, 64, 2), HeadState.FOUND, T0.toString(), T1.toString(), false, true,
                T1.toString());

        registry.mergeRecords(List.of(importedCollected, importedNotCollected, importedNewCollected), T3);

        HeadData first = registry.findAt(TestHeads.MAP_A, 1, 64, 1);
        assertTrue(first.isCollected(), "imported collection upgrades a local confirmed gift");
        assertEquals(T3.toString(), first.getCollectedAt());
        assertTrue(localCollectedRecord.isCollected(), "a non-collected import never uncollects a local gift");
        assertEquals(T2.toString(), localCollectedRecord.getCollectedAt());

        registry.mergeRecords(List.of(importedOlderCollected), T3);
        assertEquals(T1.toString(), localCollectedRecord.getCollectedAt(), "earliest collected date wins");

        HeadData added = registry.findAt(TestHeads.MAP_A, 3, 64, 3);
        assertEquals(HeadState.FOUND, added.getState());
        assertTrue(added.isCollected());
        assertEquals(T1.toString(), added.getCollectedAt());
    }

    // ------------------------------------------------------- gift patterns

    @Test
    @DisplayName("Gift pattern: detection creates auto-FOUND records, upgrades pending ones and never overrides a discard")
    void giftPatternDetection() {
        DetectedHead gift = TestHeads.detected(TestHeads.MAP_A, 1, 64, 1, "PLAYER", GIFT_TEXTURE, "Gift", "pid");
        assertTrue(registry.registerFromDetection(gift, T0, true));

        HeadData record = registry.findAt(TestHeads.MAP_A, 1, 64, 1);
        assertNotNull(record);
        assertEquals(HeadState.FOUND, record.getState());
        assertTrue(record.isAutoFound());
        assertEquals(T0.toString(), record.getFoundAt());
        assertEquals(T0.toString(), record.getDiscoveredAt());
        assertEquals(1, registry.statsForMap(TestHeads.MAP_A).found());
        assertEquals(0, registry.statsForMap(TestHeads.MAP_A).pending());

        // Re-detecting with or without the pattern keeps FOUND and never duplicates.
        assertFalse(registry.registerFromDetection(gift, T1, false));
        assertFalse(registry.registerFromDetection(gift, T2, true));
        assertEquals(1, registry.size());
        assertEquals(HeadState.FOUND, record.getState());
        assertTrue(record.isAutoFound());

        // An already pending record is upgraded as soon as its texture matches.
        DetectedHead pending = TestHeads.detected(TestHeads.MAP_A, 2, 64, 2, "PLAYER", "other-skin", "P", "p");
        assertTrue(TestHeads.registerPending(registry, pending, T0));
        DetectedHead nowGift = TestHeads.detected(TestHeads.MAP_A, 2, 64, 2, "PLAYER", GIFT_TEXTURE, "P", "p");
        long versionBefore = registry.version();
        assertTrue(registry.registerFromDetection(nowGift, T1, true));
        HeadData upgraded = registry.findAt(TestHeads.MAP_A, 2, 64, 2);
        assertEquals(HeadState.FOUND, upgraded.getState());
        assertTrue(upgraded.isAutoFound());
        assertEquals(T1.toString(), upgraded.getFoundAt());
        assertEquals(T0.toString(), upgraded.getDiscoveredAt());
        assertEquals(versionBefore + 1, registry.version());
        assertFalse(registry.registerFromDetection(nowGift, T2, true), "already auto-found means no further change");

        // A discarded head always stays hidden, even when its texture is a gift.
        DetectedHead discarded = TestHeads.detected(TestHeads.MAP_A, 3, 64, 3, "PLAYER", GIFT_TEXTURE, "D", "d");
        registry.applyUnmark(discarded, T0, true);
        assertFalse(registry.registerFromDetection(discarded, T1, true));
        assertEquals(HeadState.DISCARDED, registry.findAt(TestHeads.MAP_A, 3, 64, 3).getState());
        assertEquals(3, registry.size());
    }

    @Test
    @DisplayName("Discard and restore of a gift pattern head: discard hides it, restore returns auto-FOUND (blue)")
    void discardAndRestoreWithGiftPattern() {
        DetectedHead gift = TestHeads.detected(TestHeads.MAP_A, 1, 64, 1, "PLAYER", GIFT_TEXTURE, "Gift", "pid");
        registry.registerFromDetection(gift, T0, true);
        HeadData record = registry.findAt(TestHeads.MAP_A, 1, 64, 1);
        assertTrue(record.isAutoFound());

        ClickResult discard = registry.applyUnmark(gift, T1, true);
        assertEquals(ClickOutcome.DISCARDED, discard.outcome());
        assertEquals(HeadState.DISCARDED, record.getState());
        assertNull(record.getFoundAt());
        assertFalse(record.isAutoFound());
        assertEquals(0, registry.statsForMap(TestHeads.MAP_A).found());
        assertEquals(0, registry.statsForMap(TestHeads.MAP_A).localized());

        ClickResult restore = registry.applyUnmark(gift, T2, true);
        assertEquals(ClickOutcome.RESTORED_FOUND, restore.outcome());
        assertEquals(HeadState.FOUND, record.getState());
        assertTrue(record.isAutoFound());
        assertEquals(T2.toString(), record.getFoundAt());
        assertEquals(T0.toString(), record.getDiscoveredAt());

        // Without a matching pattern the same restore returns a pending white head.
        registry.applyUnmark(gift, T2, true);
        ClickResult plainRestore = registry.applyUnmark(gift, T2);
        assertEquals(ClickOutcome.RESTORED, plainRestore.outcome());
        assertEquals(HeadState.LOCALIZED, record.getState());
        assertNull(record.getFoundAt());
        assertFalse(record.isAutoFound());
    }

    @Test
    @DisplayName("Gift signatures upgrade only pending matching heads; removal reverts only auto-found ones")
    void applyAndRevertGiftSignatures() {
        GiftSignatures signatures = new GiftSignatures(tempDir.resolve("gift-textures.json"));
        assertTrue(signatures.add(GIFT_TEXTURE));

        DetectedHead pendingGift = TestHeads.detected(TestHeads.MAP_A, 1, 64, 1, "PLAYER", GIFT_TEXTURE, "A", "a");
        DetectedHead pendingOther = TestHeads.detected(TestHeads.MAP_A, 2, 64, 2, "PLAYER", "skin-other", "B", "b");
        DetectedHead discardedGift = TestHeads.detected(TestHeads.MAP_A, 3, 64, 3, "PLAYER", GIFT_TEXTURE, "C", "c");
        DetectedHead manualGift = TestHeads.detected(TestHeads.MAP_A, 4, 64, 4, "PLAYER", GIFT_TEXTURE, "D", "d");
        DetectedHead uppercaseGift = TestHeads.detected(TestHeads.MAP_A, 5, 64, 5, "PLAYER", GIFT_TEXTURE.toUpperCase(), "E", "e");
        TestHeads.registerPending(registry, pendingGift, T0);
        TestHeads.registerPending(registry, pendingOther, T0);
        registry.applyUnmark(discardedGift, T0);
        registry.applyClick(manualGift, T0);
        TestHeads.registerPending(registry, uppercaseGift, T0);

        long versionBefore = registry.version();
        assertEquals(2, registry.applyGiftSignatures(signatures, T1));
        assertEquals(versionBefore + 1, registry.version());

        HeadData auto1 = registry.findAt(TestHeads.MAP_A, 1, 64, 1);
        HeadData other = registry.findAt(TestHeads.MAP_A, 2, 64, 2);
        HeadData discarded = registry.findAt(TestHeads.MAP_A, 3, 64, 3);
        HeadData manual = registry.findAt(TestHeads.MAP_A, 4, 64, 4);
        HeadData auto2 = registry.findAt(TestHeads.MAP_A, 5, 64, 5);
        assertEquals(HeadState.FOUND, auto1.getState());
        assertTrue(auto1.isAutoFound());
        assertEquals(T1.toString(), auto1.getFoundAt());
        assertEquals(HeadState.LOCALIZED, other.getState());
        assertFalse(other.isAutoFound());
        assertEquals(HeadState.DISCARDED, discarded.getState());
        assertFalse(discarded.isAutoFound());
        assertEquals(HeadState.FOUND, manual.getState());
        assertFalse(manual.isAutoFound());
        assertEquals(T0.toString(), manual.getFoundAt());
        assertEquals(HeadState.FOUND, auto2.getState());
        assertTrue(auto2.isAutoFound());

        assertEquals(0, registry.applyGiftSignatures(signatures, T2), "idempotent");
        assertEquals(versionBefore + 1, registry.version());
        assertEquals(HeadStats.of(3, 3), registry.statsForMap(TestHeads.MAP_A));

        // A left click on an auto-found head confirms it manually: provenance
        // changes, state does not, and removal will no longer revert it.
        long versionBeforeClick = registry.version();
        ClickResult confirm = registry.applyClick(pendingGift, T2);
        assertEquals(ClickOutcome.ALREADY_FOUND, confirm.outcome());
        assertFalse(auto1.isAutoFound());
        assertEquals(HeadState.FOUND, auto1.getState());
        assertEquals(T1.toString(), auto1.getFoundAt());
        assertEquals(versionBeforeClick + 1, registry.version());
        assertFalse(registry.applyClick(pendingGift, T2).record().isAutoFound());
        assertEquals(versionBeforeClick + 1, registry.version(), "confirming twice changes nothing");

        long versionBeforeRevert = registry.version();
        assertEquals(1, registry.revertAutoFound(GIFT_TEXTURE.toUpperCase()), "only auto2 is still automatic");
        assertEquals(versionBeforeRevert + 1, registry.version());
        assertEquals(HeadState.FOUND, auto1.getState(), "manually confirmed head stays found");
        assertFalse(auto1.isAutoFound());
        assertEquals(HeadState.LOCALIZED, auto2.getState());
        assertNull(auto2.getFoundAt());
        assertFalse(auto2.isAutoFound());
        assertEquals(HeadState.FOUND, manual.getState());
        assertEquals(HeadState.DISCARDED, discarded.getState());
        assertEquals(0, registry.revertAutoFound(GIFT_TEXTURE));
        assertEquals(0, registry.revertAutoFound(null));
    }

    @Test
    @DisplayName("Import keeps manual FOUND over auto-FOUND and sanitize clears autoFound outside FOUND")
    void autoFoundMergeAndSanitize() {
        registry.registerFromDetection(TestHeads.detected(TestHeads.MAP_A, 1, 64, 1, "PLAYER", GIFT_TEXTURE, "A", "a"),
                T0, true);
        registry.applyClick(TestHeads.detected(TestHeads.MAP_A, 2, 64, 2, "PLAYER", GIFT_TEXTURE, "B", "b"), T0);
        TestHeads.registerPending(registry,
                TestHeads.detected(TestHeads.MAP_A, 3, 64, 3, "PLAYER", "other", "C", "c"), T0);

        HeadData importedManual = new HeadData("imp-1", TestHeads.MAP_A, 1, 64, 1, "PLAYER", GIFT_TEXTURE, "A", "a",
                HeadGeometry.fallbackBox(1, 64, 1), HeadState.FOUND, T1.toString(), T1.toString(), false);
        HeadData importedAuto = new HeadData("imp-2", TestHeads.MAP_A, 2, 64, 2, "PLAYER", GIFT_TEXTURE, "B", "b",
                HeadGeometry.fallbackBox(2, 64, 2), HeadState.FOUND, T1.toString(), T1.toString(), true);
        HeadData importedAutoPending = new HeadData("imp-3", TestHeads.MAP_A, 3, 64, 3, "PLAYER", GIFT_TEXTURE, "C", "c",
                HeadGeometry.fallbackBox(3, 64, 3), HeadState.LOCALIZED, T1.toString(), null, true);

        registry.mergeRecords(List.of(importedManual, importedAuto, importedAutoPending), T2);

        HeadData first = registry.findAt(TestHeads.MAP_A, 1, 64, 1);
        assertEquals(HeadState.FOUND, first.getState());
        assertFalse(first.isAutoFound(), "imported manual confirmation wins");
        HeadData second = registry.findAt(TestHeads.MAP_A, 2, 64, 2);
        assertEquals(HeadState.FOUND, second.getState());
        assertFalse(second.isAutoFound(), "imported auto-FOUND never weakens a local manual FOUND");
        assertEquals(T0.toString(), second.getFoundAt());
        HeadData third = registry.findAt(TestHeads.MAP_A, 3, 64, 3);
        assertEquals(HeadState.LOCALIZED, third.getState(), "non-FOUND import keeps the local pending state");
        assertFalse(third.isAutoFound());

        HeadData dirtyPending = new HeadData("imp-4", TestHeads.MAP_A, 4, 64, 4, "PLAYER", GIFT_TEXTURE, "D", "d",
                HeadGeometry.fallbackBox(4, 64, 4), HeadState.LOCALIZED, T1.toString(), T2.toString(), true);
        dirtyPending.sanitize();
        assertFalse(dirtyPending.isAutoFound());
        assertNull(dirtyPending.getFoundAt());

        HeadData importedNewAuto = new HeadData("imp-5", TestHeads.MAP_A, 5, 64, 5, "PLAYER", GIFT_TEXTURE, "E", "e",
                HeadGeometry.fallbackBox(5, 64, 5), HeadState.FOUND, T1.toString(), T1.toString(), true);
        HeadRegistry.MergeResult added = registry.mergeRecords(List.of(importedNewAuto), T2);
        assertEquals(1, added.added());
        HeadData fifth = registry.findAt(TestHeads.MAP_A, 5, 64, 5);
        assertEquals(HeadState.FOUND, fifth.getState());
        assertTrue(fifth.isAutoFound());
    }
}
