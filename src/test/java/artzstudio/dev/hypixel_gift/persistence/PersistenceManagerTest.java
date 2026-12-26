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

package artzstudio.dev.hypixel_gift.persistence;

import artzstudio.dev.hypixel_gift.config.TrackerSettings;
import artzstudio.dev.hypixel_gift.domain.model.*;
import artzstudio.dev.hypixel_gift.domain.tracking.HeadRegistry;
import artzstudio.dev.hypixel_gift.support.MutableClock;
import artzstudio.dev.hypixel_gift.support.TestHeads;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class PersistenceManagerTest {
    private static final Instant START = Instant.parse("2026-12-21T10:00:00Z");
    private static final String VALID_RECORD_JSON = """
            {"id":"ok-id","mapId":"map-a","x":1,"y":2,"z":3,"headType":"PLAYER","textureId":"tex","profileName":"Name","profileId":"pid","box":[1.0,2.0,3.0,1.5,2.5,3.5],"state":"FOUND","discoveredAt":"2026-12-21T10:00:00Z","foundAt":"2026-12-21T10:01:00Z"}
            """;

    @TempDir
    Path tempDir;

    private MutableClock clock;
    private PersistenceManager persistence;
    private TrackerSettings settings;

    private static HeadRegistry sampleRegistry() {
        HeadRegistry registry = new HeadRegistry();
        TestHeads.registerPending(registry, new DetectedHead(TestHeads.MAP_A, 10, 64, -20, "PLAYER", "skin-a", "Alice",
                "profile-a", HeadGeometry.fallbackBox(10, 64, -20)), Instant.parse("2026-12-20T09:00:00Z"));
        DetectedHead bedWars = new DetectedHead(TestHeads.MAP_B, 3, 70, 8, "SKELETON", "skin-b", null, null,
                new double[]{3.25, 70.0, 8.25, 3.75, 70.5, 8.75});
        TestHeads.registerPending(registry, bedWars, Instant.parse("2026-12-20T09:30:00Z"));
        registry.applyClick(bedWars, Instant.parse("2026-12-20T10:00:00Z"));
        return registry;
    }

    private static void assertRecordsEqual(HeadData expected, HeadData actual) {
        assertEquals(expected.getId(), actual.getId());
        assertEquals(expected.getMapId(), actual.getMapId());
        assertEquals(expected.getX(), actual.getX());
        assertEquals(expected.getY(), actual.getY());
        assertEquals(expected.getZ(), actual.getZ());
        assertEquals(expected.getHeadType(), actual.getHeadType());
        assertEquals(expected.getTextureId(), actual.getTextureId());
        assertEquals(expected.getProfileName(), actual.getProfileName());
        assertEquals(expected.getProfileId(), actual.getProfileId());
        assertEquals(expected.getState(), actual.getState());
        assertEquals(expected.getDiscoveredAt(), actual.getDiscoveredAt());
        assertEquals(expected.getFoundAt(), actual.getFoundAt());
        assertArrayEquals(expected.getBox(), actual.getBox());
    }

    private static List<String> ids(List<HeadData> records) {
        List<String> ids = new ArrayList<>();
        for (HeadData record : records) {
            ids.add(record.getId());
        }
        return ids;
    }

    private static String read(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new AssertionError(exception);
        }
    }

    @BeforeEach
    void setUp() {
        clock = new MutableClock(START);
        persistence = new PersistenceManager(tempDir.resolve("presents-tracker"), clock);
        settings = new TrackerSettings();
    }

    private HeadRegistry registryWith(int count, Instant at) {
        HeadRegistry registry = new HeadRegistry();
        for (int i = 0; i < count; i++) {
            TestHeads.registerPending(registry, TestHeads.detected(TestHeads.MAP_A, i, 64, 0), at);
        }
        return registry;
    }

    private void saveRegistry(HeadRegistry registry) {
        assertTrue(persistence.save(registry.allRecords(), settings), "save must succeed");
    }

    private void writeMain(String content) throws IOException {
        Files.createDirectories(persistence.baseDir());
        Files.writeString(persistence.dataFile(), content, StandardCharsets.UTF_8);
    }

    private void writeTemp(byte[] content) throws IOException {
        Files.createDirectories(persistence.baseDir());
        Files.write(persistence.tempFile(), content);
    }

    @Test
    @DisplayName("Save and load round-trips every field for every map")
    void saveAndLoadRoundTrip() {
        HeadRegistry registry = sampleRegistry();
        saveRegistry(registry);

        Path file = persistence.dataFile();
        assertTrue(Files.exists(file));
        assertFalse(Files.exists(persistence.tempFile()), "atomic write must clean up its temp file");

        JsonObject root = JsonParser.parseString(read(file)).getAsJsonObject();
        assertEquals(1, root.get("version").getAsInt());
        assertEquals(START.toString(), root.get("savedAt").getAsString());
        assertEquals(2, root.getAsJsonArray("records").size());

        // A brand new persistence manager + registry simulate reopening Minecraft.
        PersistenceManager reopened = new PersistenceManager(persistence.baseDir(), clock);
        PersistenceManager.LoadResult result = reopened.load();
        assertFalse(result.hasWarning(), "healthy file must load without warnings");
        assertFalse(result.recoveredFromBackup());
        assertEquals(2, result.records().size());

        HeadRegistry reloaded = new HeadRegistry();
        for (HeadData record : result.records()) {
            assertTrue(reloaded.loadRecord(record));
        }

        assertRecordsEqual(registry.findAt(TestHeads.MAP_A, 10, 64, -20), reloaded.findAt(TestHeads.MAP_A, 10, 64, -20));
        assertRecordsEqual(registry.findAt(TestHeads.MAP_B, 3, 70, 8), reloaded.findAt(TestHeads.MAP_B, 3, 70, 8));
        assertEquals(HeadStats.of(0, 0), reloaded.statsForMap(TestHeads.MAP_A),
                "legacy pending heads are stored but no longer counted");
        assertEquals(HeadStats.of(1, 1), reloaded.statsForMap(TestHeads.MAP_B));
    }

    @Test
    @DisplayName("Recovery after closing Minecraft: state survives and clicking again keeps FOUND")
    void recoveryAfterRestart() {
        HeadRegistry registry = sampleRegistry();
        saveRegistry(registry);

        PersistenceManager reopened = new PersistenceManager(persistence.baseDir(), clock);
        HeadRegistry reloaded = new HeadRegistry();
        for (HeadData record : reopened.load().records()) {
            reloaded.loadRecord(record);
        }

        assertEquals(HeadState.LOCALIZED, reloaded.findAt(TestHeads.MAP_A, 10, 64, -20).getState());
        assertEquals(HeadState.FOUND, reloaded.findAt(TestHeads.MAP_B, 3, 70, 8).getState());

        HeadRegistry.ClickResult click = reloaded.applyClick(
                new DetectedHead(TestHeads.MAP_B, 3, 70, 8, "SKELETON", "skin-b", null, null,
                        HeadGeometry.fallbackBox(3, 70, 8)),
                START);
        assertEquals(HeadRegistry.ClickOutcome.ALREADY_FOUND, click.outcome());
        assertEquals(Instant.parse("2026-12-20T10:00:00Z").toString(), click.record().getFoundAt());
        assertEquals(2, reloaded.size());

        // A plain head detected for the first time after the restart is no longer
        // auto-registered: only gift textures (or clicks) create records.
        assertFalse(reloaded.registerFromDetection(TestHeads.detected(TestHeads.MAP_B, 4, 70, 8), START, false));
        assertNull(reloaded.findAt(TestHeads.MAP_B, 4, 70, 8));
        assertEquals(2, reloaded.size());
    }

    @Test
    @DisplayName("Discarded state round-trips through presents.json and stays out of the HUD statistics")
    void discardedStateRoundTrips() {
        HeadRegistry registry = new HeadRegistry();
        DetectedHead decoy = TestHeads.detected(TestHeads.MAP_A, 1, 64, 1);
        DetectedHead pending = TestHeads.detected(TestHeads.MAP_A, 2, 64, 2);
        DetectedHead gift = TestHeads.detected(TestHeads.MAP_A, 3, 64, 3);
        TestHeads.registerPending(registry, decoy, START);
        TestHeads.registerPending(registry, pending, START);
        TestHeads.registerPending(registry, gift, START);
        registry.applyUnmark(decoy, START);
        registry.applyClick(gift, START);
        saveRegistry(registry);

        PersistenceManager reopened = new PersistenceManager(persistence.baseDir(), clock);
        PersistenceManager.LoadResult result = reopened.load();
        assertFalse(result.hasWarning());
        assertEquals(3, result.records().size());

        HeadRegistry reloaded = new HeadRegistry();
        for (HeadData record : result.records()) {
            assertTrue(reloaded.loadRecord(record));
        }
        assertEquals(HeadState.DISCARDED, reloaded.findAt(TestHeads.MAP_A, 1, 64, 1).getState());
        assertNull(reloaded.findAt(TestHeads.MAP_A, 1, 64, 1).getFoundAt());
        assertEquals(HeadState.LOCALIZED, reloaded.findAt(TestHeads.MAP_A, 2, 64, 2).getState());
        assertEquals(HeadState.FOUND, reloaded.findAt(TestHeads.MAP_A, 3, 64, 3).getState());
        assertEquals(HeadStats.of(1, 1), reloaded.statsForMap(TestHeads.MAP_A));

        // Re-detecting the discarded head after the restart keeps it hidden.
        assertFalse(reloaded.registerFromDetection(decoy, START, false));
        assertEquals(HeadState.DISCARDED, reloaded.findAt(TestHeads.MAP_A, 1, 64, 1).getState());
        assertEquals(3, reloaded.size());
    }

    @Test
    @DisplayName("Backups are periodic, rotated to maxBackups and contain the previous valid state")
    void periodicBackupsAndRotation() throws IOException {
        HeadRegistry registry = registryWith(1, START);
        saveRegistry(registry); // 10:00 - no main file existed, so no backup yet
        assertTrue(persistence.listBackups().isEmpty());

        registry = registryWith(2, START);
        clock.advance(Duration.ofMinutes(1));
        saveRegistry(registry); // 10:01 - first backup (of the 1-record state)
        List<Path> backups = persistence.listBackups();
        assertEquals(1, backups.size());
        assertEquals("presents-20261221-100100-000.json", backups.get(0).getFileName().toString());
        assertEquals(1, persistence.parseImport(backups.get(0)).size());

        clock.advance(Duration.ofMinutes(5));
        HeadRegistry three = registryWith(3, START);
        saveRegistry(three); // 10:06 - backup of 2-record state
        backups = persistence.listBackups();
        assertEquals(2, backups.size());
        assertEquals("presents-20261221-100600-000.json", backups.get(0).getFileName().toString());
        assertEquals(2, persistence.parseImport(backups.get(0)).size());

        clock.advance(Duration.ofMinutes(1));
        saveRegistry(three); // 10:07 - interval not elapsed, no new backup
        assertEquals(2, persistence.listBackups().size());

        settings.setMaxBackups(2);
        clock.advance(Duration.ofMinutes(4));
        HeadRegistry four = registryWith(4, START);
        saveRegistry(four); // 10:11 - backup of 3-record state, rotation removes 10:01
        backups = persistence.listBackups();
        assertEquals(2, backups.size());
        assertEquals("presents-20261221-101100-000.json", backups.get(0).getFileName().toString());
        assertEquals("presents-20261221-100600-000.json", backups.get(1).getFileName().toString());
        assertEquals(3, persistence.parseImport(backups.get(0)).size());
        assertEquals(2, persistence.parseImport(backups.get(1)).size());

        clock.advance(Duration.ofMinutes(5));
        HeadRegistry five = registryWith(5, START);
        saveRegistry(five); // 10:16 - backup of 4-record state, rotation removes 10:06
        backups = persistence.listBackups();
        assertEquals(2, backups.size());
        assertEquals("presents-20261221-101600-000.json", backups.get(0).getFileName().toString());
        assertEquals("presents-20261221-101100-000.json", backups.get(1).getFileName().toString());
        assertEquals(4, persistence.parseImport(backups.get(0)).size());
        assertEquals(5, persistence.parseImport(persistence.dataFile()).size());

        // Reopening within the interval must not immediately create another backup.
        PersistenceManager reopened = new PersistenceManager(persistence.baseDir(), clock);
        clock.advance(Duration.ofMinutes(1));
        assertTrue(reopened.save(five.allRecords(), settings));
        assertEquals(2, reopened.listBackups().size());

        clock.advance(Duration.ofMinutes(4));
        assertTrue(reopened.save(five.allRecords(), settings));
        assertEquals("presents-20261221-102100-000.json", reopened.listBackups().get(0).getFileName().toString());
        assertEquals(2, reopened.listBackups().size());
    }

    @Test
    @DisplayName("Zero backup interval creates a backup on every save")
    void zeroBackupInterval() throws IOException {
        settings.setBackupIntervalMinutes(0);
        HeadRegistry registry = registryWith(1, START);
        saveRegistry(registry);
        clock.advance(Duration.ofSeconds(1));
        saveRegistry(registryWith(2, START));
        clock.advance(Duration.ofSeconds(1));
        saveRegistry(registryWith(3, START));

        assertEquals(2, persistence.listBackups().size());
        assertEquals(2, persistence.parseImport(persistence.listBackups().get(0)).size());
        assertEquals(1, persistence.parseImport(persistence.listBackups().get(1)).size());
    }

    @Test
    @DisplayName("A corrupt main file is moved aside and the newest valid backup is restored")
    void corruptMainRecoversFromNewestBackup() throws IOException {
        HeadRegistry one = registryWith(1, START);
        saveRegistry(one);
        clock.advance(Duration.ofMinutes(6));
        HeadRegistry two = registryWith(2, START);
        saveRegistry(two); // backup = 1 record
        clock.advance(Duration.ofMinutes(6));
        HeadRegistry three = registryWith(3, START);
        saveRegistry(three); // backup = 2 records
        clock.advance(Duration.ofMinutes(1));

        // Simulate a crash/half-written file from an older version or external corruption.
        writeMain("{\"version\":1,\"records\":[{\"id\":\"broken\"");

        PersistenceManager reopened = new PersistenceManager(persistence.baseDir(), clock);
        PersistenceManager.LoadResult result = reopened.load();

        assertTrue(result.recoveredFromBackup());
        assertTrue(result.hasWarning());
        assertEquals(2, result.records().size(), "newest valid backup holds the 2-record state");
        assertEquals(ids(two.allRecords()), ids(result.records()));

        try (var files = Files.list(persistence.backupsDir())) {
            List<String> names = files.map(path -> path.getFileName().toString()).toList();
            assertTrue(names.stream().anyMatch(name -> name.startsWith("corrupt-presents-")), "damaged file must be preserved: " + names);
            assertEquals(3, names.size(), "two valid backups plus the corrupt file");
        }

        // Main file was rewritten with the recovered data, so the next load is clean.
        PersistenceManager.LoadResult second = new PersistenceManager(persistence.baseDir(), clock).load();
        assertFalse(second.hasWarning());
        assertFalse(second.recoveredFromBackup());
        assertEquals(ids(two.allRecords()), ids(second.records()));
    }

    @Test
    @DisplayName("If the newest backup is also corrupt, older backups are tried")
    void corruptNewestBackupFallsBackToOlder() throws IOException {
        saveRegistry(registryWith(1, START));
        clock.advance(Duration.ofMinutes(6));
        saveRegistry(registryWith(2, START));
        clock.advance(Duration.ofMinutes(6));
        saveRegistry(registryWith(3, START));

        List<Path> backups = persistence.listBackups();
        assertEquals(2, backups.size());
        Files.writeString(backups.get(0), "not json at all", StandardCharsets.UTF_8);
        writeMain("{ truncated");

        PersistenceManager.LoadResult result = persistence.load();

        assertTrue(result.recoveredFromBackup());
        assertEquals(1, result.records().size());
        assertEquals(1, persistence.parseImport(persistence.dataFile()).size());
    }

    @Test
    @DisplayName("A corrupt main file with no backups yields an empty registry and a warning")
    void corruptMainWithoutBackups() throws IOException {
        writeMain("garbage");

        PersistenceManager.LoadResult result = persistence.load();

        assertTrue(result.records().isEmpty());
        assertTrue(result.hasWarning());
        assertFalse(result.recoveredFromBackup());
        assertFalse(Files.exists(persistence.dataFile()), "the damaged file is moved, not left in place");
        try (var files = Files.list(persistence.backupsDir())) {
            assertTrue(files.anyMatch(path -> path.getFileName().toString().startsWith("corrupt-presents-")));
        }
    }

    @Test
    @DisplayName("Interrupted first save is recovered from presents.json.tmp")
    void interruptedFirstSaveRecoveredFromTempFile() throws IOException {
        byte[] data = persistence.serialize(sampleRegistry().allRecords(), START).getBytes(StandardCharsets.UTF_8);
        writeTemp(data);

        PersistenceManager reopened = new PersistenceManager(persistence.baseDir(), clock);
        PersistenceManager.LoadResult result = reopened.load();

        assertTrue(result.recoveredFromBackup());
        assertTrue(result.hasWarning());
        assertEquals(2, result.records().size());
        assertFalse(Files.exists(persistence.tempFile()), "temp file is promoted to main");
        assertTrue(Files.exists(persistence.dataFile()));
        assertEquals(2, persistence.parseImport(persistence.dataFile()).size());

        PersistenceManager.LoadResult clean = new PersistenceManager(persistence.baseDir(), clock).load();
        assertFalse(clean.hasWarning());
        assertEquals(2, clean.records().size());
    }

    @Test
    @DisplayName("A complete leftover temp file is the interrupted newer save and is promoted over the older main")
    void validTempIsPromotedOverOlderMain() throws IOException {
        saveRegistry(registryWith(1, START));
        clock.advance(Duration.ofMinutes(1));
        byte[] newer = persistence.serialize(registryWith(9, START).allRecords(), clock.instant())
                .getBytes(StandardCharsets.UTF_8);
        Files.write(persistence.tempFile(), newer);

        PersistenceManager reopened = new PersistenceManager(persistence.baseDir(), clock);
        PersistenceManager.LoadResult result = reopened.load();

        assertTrue(result.recoveredFromBackup());
        assertTrue(result.hasWarning());
        assertEquals(9, result.records().size());
        assertFalse(Files.exists(persistence.tempFile()));
        assertEquals(9, persistence.parseImport(persistence.dataFile()).size(), "main now holds the recovered state");
    }

    @Test
    @DisplayName("An incomplete temp file (crash while writing) is discarded and the complete main file is kept")
    void corruptTempFallsBackToMain() throws IOException {
        saveRegistry(registryWith(1, START));
        writeTemp("{\"version\":1,\"records\":[{\"id\":\"half".getBytes(StandardCharsets.UTF_8));

        PersistenceManager.LoadResult result = persistence.load();

        assertFalse(result.recoveredFromBackup());
        assertEquals(1, result.records().size());
        assertTrue(result.hasWarning());
        assertTrue(result.warning().contains("presents.json.tmp"));
        assertFalse(Files.exists(persistence.tempFile()));
        assertEquals(1, persistence.parseImport(persistence.dataFile()).size());
        try (var files = Files.list(persistence.backupsDir())) {
            assertTrue(files.anyMatch(path -> path.getFileName().toString().startsWith("corrupt-tmp-")));
        }
    }

    @Test
    @DisplayName("Invalid individual records are skipped without losing the valid ones")
    void invalidRecordsAreSkipped() throws IOException {
        String json = "{\"version\":1,\"savedAt\":\"2026-12-21T10:00:00Z\",\"records\":["
                + VALID_RECORD_JSON + ","
                + "{\"id\":\"bad-state\",\"mapId\":\"m\",\"x\":1,\"y\":2,\"z\":3,\"headType\":\"PLAYER\",\"box\":[1,2,3,1.5,2.5,3.5],\"state\":\"NOPE\",\"discoveredAt\":\"2026-12-21T10:00:00Z\"},"
                + "{\"id\":\"bad-type\",\"mapId\":\"m\",\"x\":\"oops\",\"y\":2,\"z\":3,\"headType\":\"PLAYER\",\"state\":\"LOCALIZED\",\"discoveredAt\":\"2026-12-21T10:00:00Z\"},"
                + "{\"id\":\"bad-date\",\"mapId\":\"m\",\"x\":1,\"y\":2,\"z\":3,\"headType\":\"PLAYER\",\"state\":\"LOCALIZED\",\"discoveredAt\":\"yesterday\"},"
                + "\"not-an-object\","
                + "{\"id\":\"no-box\",\"mapId\":\"m\",\"x\":1,\"y\":2,\"z\":3,\"headType\":\"PLAYER\",\"state\":\"LOCALIZED\",\"discoveredAt\":\"2026-12-21T10:00:00Z\"}"
                + "]}";
        writeMain(json);

        PersistenceManager.LoadResult result = persistence.load();

        assertEquals(1, result.records().size());
        assertEquals("ok-id", result.records().get(0).getId());
        assertEquals(HeadState.FOUND, result.records().get(0).getState());
        assertArrayEquals(new double[]{1.0, 2.0, 3.0, 1.5, 2.5, 3.5}, result.records().get(0).getBox());
        assertNotNull(result.warning());
        assertTrue(result.warning().contains("5"), "warning should mention the 5 skipped records: " + result.warning());
        assertFalse(result.recoveredFromBackup());
    }

    @Test
    @DisplayName("Unsupported or missing version is treated as an unreadable file")
    void unsupportedVersionIsMovedAside() throws IOException {
        writeMain("{\"version\":99,\"records\":[]}");

        PersistenceManager.LoadResult result = persistence.load();

        assertTrue(result.records().isEmpty());
        assertTrue(result.hasWarning());
        assertFalse(result.recoveredFromBackup());
        assertFalse(Files.exists(persistence.dataFile()));
    }

    @Test
    @DisplayName("Export writes a readable file and parseImport validates imports")
    void exportAndImportParsing() throws IOException {
        HeadRegistry registry = sampleRegistry();
        Path exported = persistence.export(registry.allRecords());

        assertEquals(persistence.exportsDir(), exported.getParent());
        assertTrue(exported.getFileName().toString().startsWith("presents-export-"));
        assertTrue(exported.getFileName().toString().endsWith(".json"));
        List<HeadData> parsed = persistence.parseImport(exported);
        assertEquals(2, parsed.size());
        assertRecordsEqual(registry.findAt(TestHeads.MAP_A, 10, 64, -20), parsed.get(0));
        assertRecordsEqual(registry.findAt(TestHeads.MAP_B, 3, 70, 8), parsed.get(1));

        // A second export at the same instant gets a unique name instead of overwriting the first.
        Path secondExport = persistence.export(registry.allRecords());
        assertNotEquals(secondExport, exported);
        assertTrue(Files.exists(exported));

        // Bare array format is accepted too.
        Path bareArray = tempDir.resolve("array.json");
        Files.writeString(bareArray, "[" + VALID_RECORD_JSON + ", {\"id\":\"incomplete\"}]", StandardCharsets.UTF_8);
        List<HeadData> fromArray = persistence.parseImport(bareArray);
        assertEquals(1, fromArray.size());
        assertEquals("ok-id", fromArray.get(0).getId());

        Path invalidJson = tempDir.resolve("broken.json");
        Files.writeString(invalidJson, "{ not json", StandardCharsets.UTF_8);
        assertThrows(PersistenceException.class, () -> persistence.parseImport(invalidJson));

        assertThrows(PersistenceException.class, () -> persistence.parseImport(tempDir.resolve("missing.json")));

        Path noRecords = tempDir.resolve("no-records.json");
        Files.writeString(noRecords, "{\"version\":1,\"savedAt\":\"2026-12-21T10:00:00Z\"}", StandardCharsets.UTF_8);
        assertThrows(PersistenceException.class, () -> persistence.parseImport(noRecords));

        Path futureVersion = tempDir.resolve("future.json");
        Files.writeString(futureVersion, "{\"version\":2,\"records\":[]}", StandardCharsets.UTF_8);
        assertThrows(PersistenceException.class, () -> persistence.parseImport(futureVersion));

        Path wrongShape = tempDir.resolve("wrong-shape.json");
        Files.writeString(wrongShape, "\"just a string\"", StandardCharsets.UTF_8);
        assertThrows(PersistenceException.class, () -> persistence.parseImport(wrongShape));
    }

    @Test
    @DisplayName("Atomic write fully replaces the target and leaves no temp file")
    void atomicWriteReplacesCompletely() throws IOException {
        Path target = tempDir.resolve("nested").resolve("data.json");
        byte[] large = "x".repeat(200_000).getBytes(StandardCharsets.UTF_8);
        PersistenceManager.atomicWrite(target, large);
        assertArrayEquals(large, Files.readAllBytes(target));

        byte[] small = "small".getBytes(StandardCharsets.UTF_8);
        PersistenceManager.atomicWrite(target, small);
        assertArrayEquals(small, Files.readAllBytes(target));
        assertFalse(Files.exists(target.resolveSibling("data.json.tmp")));
        assertNull(persistence.load().warning(), "unrelated directory must not affect the tracker");
    }

    @Test
    @DisplayName("Concurrent readers only ever observe complete old or new JSON while saving")
    void concurrentReadsNeverObservePartialJson() throws Exception {
        HeadRegistry small = registryWith(3, START);
        HeadRegistry big = registryWith(200, START);
        saveRegistry(small);

        AtomicBoolean running = new AtomicBoolean(true);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicInteger reads = new AtomicInteger();
        AtomicInteger transientErrors = new AtomicInteger();

        Thread reader = new Thread(() -> {
            while (running.get() && failure.get() == null) {
                try {
                    List<HeadData> parsed = persistence.parseImport(persistence.dataFile());
                    int count = parsed.size();
                    if (count != 3 && count != 200) {
                        failure.compareAndSet(null, new AssertionError("observed partial file with " + count + " records"));
                        return;
                    }
                    reads.incrementAndGet();
                } catch (PersistenceException exception) {
                    if (exception.getCause() instanceof IOException) {
                        // On Windows a rename may briefly deny opening the target; retry.
                        transientErrors.incrementAndGet();
                        continue;
                    }
                    failure.compareAndSet(null, new AssertionError("observed incomplete/unparseable JSON", exception));
                    return;
                } catch (IOException exception) {
                    transientErrors.incrementAndGet();
                }
            }
        }, "json-reader");
        reader.setDaemon(true);
        reader.start();

        for (int i = 0; i < 60 && failure.get() == null; i++) {
            assertTrue(persistence.save((i % 2 == 0 ? big : small).allRecords(), settings));
            Thread.yield();
        }
        running.set(false);
        reader.join(10_000);

        assertNull(failure.get(), () -> "reader failed: " + failure.get());
        assertTrue(reads.get() > 0, "reader should have completed at least one read");
        assertTrue(transientErrors.get() < 1_000, "too many transient open errors: " + transientErrors.get());
        List<HeadData> finalRecords = persistence.parseImport(persistence.dataFile());
        assertTrue(finalRecords.size() == 3 || finalRecords.size() == 200);
    }

    @Test
    @DisplayName("autoFound flag round-trips through presents.json and records without it load as manual")
    void autoFoundRoundTrip() throws IOException {
        HeadRegistry registry = new HeadRegistry();
        DetectedHead gift = new DetectedHead(TestHeads.MAP_A, 7, 64, 7, "PLAYER", "tex-gift", "Gift", "gid",
                HeadGeometry.fallbackBox(7, 64, 7));
        registry.registerFromDetection(gift, START, true);
        TestHeads.registerPending(registry, TestHeads.detected(TestHeads.MAP_A, 8, 64, 8), START);
        saveRegistry(registry);

        PersistenceManager.LoadResult loaded = persistence.load();
        assertFalse(loaded.hasWarning());
        assertEquals(2, loaded.records().size());
        HeadData auto = null;
        HeadData pending = null;
        for (HeadData record : loaded.records()) {
            if (record.getX() == 7) {
                auto = record;
            } else {
                pending = record;
            }
        }
        assertNotNull(auto);
        assertEquals(HeadState.FOUND, auto.getState());
        assertTrue(auto.isAutoFound());
        assertEquals(START.toString(), auto.getFoundAt());
        assertNotNull(pending);
        assertEquals(HeadState.LOCALIZED, pending.getState());
        assertFalse(pending.isAutoFound());

        writeMain("{\"version\":1,\"savedAt\":\"" + START + "\",\"records\":[" + VALID_RECORD_JSON.trim() + "]}");
        PersistenceManager.LoadResult legacy = persistence.load();
        assertFalse(legacy.hasWarning());
        assertEquals(1, legacy.records().size());
        assertEquals(HeadState.FOUND, legacy.records().get(0).getState());
        assertFalse(legacy.records().get(0).isAutoFound(), "old files without autoFound stay manually FOUND");
    }

    @Test
    @DisplayName("collected flag and date round-trip through presents.json and old records load as not collected")
    void collectedRoundTrip() throws IOException {
        HeadData collected = new HeadData("id-collected", TestHeads.MAP_A, 3, 64, 3, "PLAYER", "tex", "Gift", "gid",
                HeadGeometry.fallbackBox(3, 64, 3), HeadState.FOUND, START.toString(), START.toString(), false, true,
                START.plusSeconds(60).toString());
        HeadData pending = new HeadData("id-pending", TestHeads.MAP_A, 4, 64, 4, "PLAYER", "tex", "Gift", "gid",
                HeadGeometry.fallbackBox(4, 64, 4), HeadState.FOUND, START.toString(), START.toString());
        assertTrue(persistence.save(List.of(collected, pending), settings));

        PersistenceManager.LoadResult loaded = persistence.load();
        assertFalse(loaded.hasWarning());
        assertEquals(2, loaded.records().size());
        for (HeadData record : loaded.records()) {
            if (record.getX() == 3) {
                assertTrue(record.isCollected());
                assertEquals(START.plusSeconds(60).toString(), record.getCollectedAt());
            } else {
                assertFalse(record.isCollected());
                assertNull(record.getCollectedAt());
            }
        }

        writeMain("{\"version\":1,\"savedAt\":\"" + START + "\",\"records\":[" + VALID_RECORD_JSON.trim() + "]}");
        PersistenceManager.LoadResult legacy = persistence.load();
        assertFalse(legacy.hasWarning());
        assertFalse(legacy.records().get(0).isCollected(), "old files without collected load as not collected");
        assertNull(legacy.records().get(0).getCollectedAt());
    }
}
