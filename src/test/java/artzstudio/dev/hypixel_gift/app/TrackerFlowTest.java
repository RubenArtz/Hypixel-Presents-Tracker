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

package artzstudio.dev.hypixel_gift.app;

import artzstudio.dev.hypixel_gift.config.ConfigManager;
import artzstudio.dev.hypixel_gift.domain.identity.HeadIdentifier;
import artzstudio.dev.hypixel_gift.domain.model.DetectedHead;
import artzstudio.dev.hypixel_gift.domain.model.HeadData;
import artzstudio.dev.hypixel_gift.domain.model.HeadState;
import artzstudio.dev.hypixel_gift.domain.model.HeadStats;
import artzstudio.dev.hypixel_gift.domain.tracking.HeadRegistry;
import artzstudio.dev.hypixel_gift.persistence.PersistenceManager;
import artzstudio.dev.hypixel_gift.support.MutableClock;
import artzstudio.dev.hypixel_gift.support.TestHeads;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end flow through the pure tracker layer: gift-pattern auto
 * registration on detection, manual clicks, discarding decoys, persist,
 * "restart", map switching, crash during save, full reset and JSON
 * export/import.
 */
class TrackerFlowTest {
    private static final Instant START = Instant.parse("2026-12-21T12:00:00Z");

    @TempDir
    Path tempDir;

    private Path baseDir;
    private MutableClock clock;

    @BeforeEach
    void setUp() {
        baseDir = tempDir.resolve("config").resolve("presents-tracker");
        clock = new MutableClock(START);
    }

    /**
     * Simulates closing and reopening Minecraft: brand new manager, config and registry instances.
     */
    private Session reopen() {
        PersistenceManager persistence = new PersistenceManager(baseDir, clock);
        ConfigManager config = new ConfigManager(persistence.settingsFile());
        String configWarning = config.load();
        assertNull(configWarning);
        PersistenceManager.LoadResult loaded = persistence.load();
        HeadRegistry registry = new HeadRegistry();
        for (HeadData record : loaded.records()) {
            registry.loadRecord(record);
        }
        return new Session(persistence, config, registry, loaded.warning());
    }

    @Test
    @DisplayName("Auto-registration, clicks, discards, restarts, map switching and reset preserve state without duplicates")
    void fullLifecycle() {
        DetectedHead housingGift = TestHeads.detected(TestHeads.MAP_A, 12, 65, -4);
        DetectedHead housingDecoy = TestHeads.detected(TestHeads.MAP_A, 14, 65, -4);
        DetectedHead housingPending = TestHeads.detected(TestHeads.MAP_A, 20, 65, 8);
        DetectedHead bedWarsGift = TestHeads.detected(TestHeads.MAP_B, 12, 65, -4);

        // Session 1: detecting plain heads no longer registers anything; only clicks
        // and matching gift patterns create records. A legacy white record from an
        // old presents.json is stored but hidden and not counted.
        Session session = reopen();
        assertFalse(session.registry().registerFromDetection(housingGift, clock.instant(), false));
        assertFalse(session.registry().registerFromDetection(housingDecoy, clock.instant(), false));
        assertFalse(session.registry().registerFromDetection(housingPending, clock.instant(), false));
        assertEquals(0, session.registry().size());
        assertTrue(TestHeads.registerPending(session.registry(), housingPending, clock.instant()));
        assertEquals(HeadStats.EMPTY, session.registry().statsForMap(TestHeads.MAP_A));
        assertEquals(HeadState.LOCALIZED, session.registry().findAt(TestHeads.MAP_A, 20, 65, 8).getState());
        // Repeated detection never duplicates.
        assertFalse(session.registry().registerFromDetection(housingGift, clock.instant(), false));
        assertEquals(1, session.registry().size());

        // The player visits the heads: one real gift, one decoy, one still unchecked.
        clock.advance(Duration.ofSeconds(30));
        assertEquals(HeadRegistry.ClickOutcome.FOUND, session.registry().applyClick(housingGift, clock.instant()).outcome());
        clock.advance(Duration.ofSeconds(10));
        assertEquals(HeadRegistry.ClickOutcome.DISCARDED,
                session.registry().applyUnmark(housingDecoy, clock.instant()).outcome());
        assertEquals(HeadStats.of(1, 1), session.registry().statsForMap(TestHeads.MAP_A));
        assertTrue(session.save());

        // Map B: immediate click marks a real gift.
        clock.advance(Duration.ofSeconds(30));
        assertFalse(session.registry().registerFromDetection(bedWarsGift, clock.instant(), false));
        assertEquals(HeadRegistry.ClickOutcome.FOUND, session.registry().applyClick(bedWarsGift, clock.instant()).outcome());
        assertTrue(session.save());
        assertEquals(HeadStats.of(1, 1), session.registry().statsForMap(TestHeads.MAP_A));
        assertEquals(HeadStats.of(1, 1), session.registry().statsForMap(TestHeads.MAP_B));

        // Session 2 (Minecraft restarted): all records are back with the same ids and states.
        clock.advance(Duration.ofMinutes(10));
        session = reopen();
        assertNull(session.lastWarning());
        assertEquals(4, session.registry().size());
        HeadData restoredGift = session.registry().findAt(TestHeads.MAP_A, 12, 65, -4);
        HeadData restoredDecoy = session.registry().findAt(TestHeads.MAP_A, 14, 65, -4);
        HeadData restoredPending = session.registry().findAt(TestHeads.MAP_A, 20, 65, 8);
        HeadData restoredBedWars = session.registry().findAt(TestHeads.MAP_B, 12, 65, -4);
        assertEquals(HeadState.FOUND, restoredGift.getState(), "real gift stays blue");
        assertEquals(HeadState.DISCARDED, restoredDecoy.getState(), "discarded decoy stays hidden");
        assertEquals(HeadState.LOCALIZED, restoredPending.getState(), "legacy pending head is kept in the file");
        assertEquals(HeadState.FOUND, restoredBedWars.getState());
        assertEquals(HeadIdentifier.uniqueId(TestHeads.MAP_A, 12, 65, -4), restoredGift.getId());
        assertEquals(restoredPending.getId(), HeadIdentifier.uniqueId(TestHeads.MAP_A, 20, 65, 8));
        assertEquals(HeadStats.of(1, 1), session.registry().statsForMap(TestHeads.MAP_A),
                "the hidden pending head is not counted");
        assertEquals(HeadStats.of(1, 1), session.registry().statsForMap(TestHeads.MAP_B));

        // After the restart the scan runs over the same heads: nothing is duplicated,
        // the discarded decoy stays hidden and the legacy pending head stays hidden.
        assertFalse(session.registry().registerFromDetection(housingGift, clock.instant(), false));
        assertFalse(session.registry().registerFromDetection(housingDecoy, clock.instant(), false));
        assertFalse(session.registry().registerFromDetection(housingPending, clock.instant(), false));
        assertEquals(4, session.registry().size());
        assertEquals(HeadState.DISCARDED, restoredDecoy.getState());
        assertEquals(HeadState.LOCALIZED, restoredPending.getState());

        // Clicking the already found head keeps it found; clicking the discarded decoy marks it as a real gift.
        assertEquals(HeadRegistry.ClickOutcome.ALREADY_FOUND,
                session.registry().applyClick(housingGift, clock.instant()).outcome());
        assertEquals(HeadRegistry.ClickOutcome.FOUND, session.registry().applyClick(housingDecoy, clock.instant()).outcome());
        assertEquals(4, session.registry().size());
        assertEquals(HeadStats.of(2, 2), session.registry().statsForMap(TestHeads.MAP_A));
        // Restore the decoy to discarded for the rest of the flow.
        assertEquals(HeadRegistry.ClickOutcome.DISCARDED,
                session.registry().applyUnmark(housingDecoy, clock.instant()).outcome());
        assertEquals(HeadState.DISCARDED, restoredDecoy.getState());
        assertEquals(HeadStats.of(1, 1), session.registry().statsForMap(TestHeads.MAP_A));
        assertTrue(session.save());

        // Session 3: a crash happens during the save right after a gift-pattern head is
        // auto-detected (no click at all). The complete temp file is newer than main and
        // must win on restart.
        DetectedHead crashHead = TestHeads.detected(TestHeads.MAP_A, 22, 65, 10);
        assertTrue(session.registry().registerFromDetection(crashHead, clock.instant(), true));
        byte[] interrupted = session.persistence().serialize(session.registry().allRecords(), clock.instant())
                .getBytes(StandardCharsets.UTF_8);
        try {
            Files.write(session.persistence().tempFile(), interrupted);
        } catch (IOException exception) {
            throw new AssertionError(exception);
        }

        clock.advance(Duration.ofSeconds(10));
        session = reopen();
        assertTrue(session.lastWarning() != null && session.lastWarning().contains("presents.json.tmp"));
        assertEquals(5, session.registry().size(), "the auto-registered gift saved just before the crash must survive");
        assertEquals(HeadState.FOUND, session.registry().findAt(TestHeads.MAP_A, 22, 65, 10).getState());
        assertFalse(Files.exists(session.persistence().tempFile()));
        assertTrue(session.save());

        // Export everything, reset map A, then import the export back (merge).
        Path export;
        try {
            export = session.persistence().export(session.registry().allRecords());
            Files.copy(export, session.persistence().importFile(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException exception) {
            throw new AssertionError(exception);
        }

        assertEquals(4, session.registry().resetMap(TestHeads.MAP_A));
        assertTrue(session.save());
        assertEquals(HeadStats.EMPTY, session.registry().statsForMap(TestHeads.MAP_A));
        assertEquals(HeadStats.of(1, 1), session.registry().statsForMap(TestHeads.MAP_B));

        session = reopen();
        assertEquals(1, session.registry().size(), "reset of map A must persist across restarts");
        assertEquals(HeadState.FOUND, session.registry().findAt(TestHeads.MAP_B, 12, 65, -4).getState());

        List<HeadData> imported;
        try {
            imported = session.persistence().parseImport(session.persistence().importFile());
        } catch (IOException exception) {
            throw new AssertionError(exception);
        }
        assertEquals(5, imported.size());
        HeadRegistry.MergeResult merge = session.registry().mergeRecords(imported, clock.instant());
        assertEquals(4, merge.added());
        assertEquals(1, merge.updated());
        assertEquals(0, merge.skipped());
        assertEquals(5, session.registry().size());
        assertEquals(HeadState.FOUND, session.registry().findAt(TestHeads.MAP_A, 12, 65, -4).getState());
        assertEquals(HeadState.DISCARDED, session.registry().findAt(TestHeads.MAP_A, 14, 65, -4).getState());
        assertEquals(HeadState.LOCALIZED, session.registry().findAt(TestHeads.MAP_A, 20, 65, 8).getState());
        assertEquals(HeadState.FOUND, session.registry().findAt(TestHeads.MAP_A, 22, 65, 10).getState());
        assertEquals(HeadStats.of(2, 2), session.registry().statsForMap(TestHeads.MAP_A));
        assertTrue(session.save());

        // Importing the same file again changes nothing structurally: still 5 records.
        merge = session.registry().mergeRecords(imported, clock.instant());
        assertEquals(0, merge.added());
        assertEquals(5, merge.updated());
        assertEquals(5, session.registry().size());

        // Imports cannot downgrade FOUND or resurrect DISCARDED heads.
        HeadData staleLocalized = new HeadData(restoredBedWars.getId(), TestHeads.MAP_B, 12, 65, -4, "PLAYER", null, null, null,
                null, HeadState.LOCALIZED, START.toString(), null);
        session.registry().mergeRecords(List.of(staleLocalized), clock.instant());
        assertEquals(HeadState.FOUND, session.registry().findAt(TestHeads.MAP_B, 12, 65, -4).getState());

        HeadData staleDecoy = new HeadData(restoredDecoy.getId(), TestHeads.MAP_A, 14, 65, -4, "PLAYER", null, null, null,
                null, HeadState.LOCALIZED, START.toString(), null);
        session.registry().mergeRecords(List.of(staleDecoy), clock.instant());
        assertEquals(HeadState.DISCARDED, session.registry().findAt(TestHeads.MAP_A, 14, 65, -4).getState());

        // Export files accumulate and backups were created for the periodic saves.
        assertTrue(Files.exists(export));
        assertTrue(session.persistence().listBackups().size() >= 1);
    }

    private record Session(PersistenceManager persistence, ConfigManager config, HeadRegistry registry,
                           String lastWarning) {
        boolean save() {
            return persistence.save(registry.allRecords(), config.settings());
        }
    }
}
