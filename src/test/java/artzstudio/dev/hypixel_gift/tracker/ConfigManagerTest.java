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

package artzstudio.dev.hypixel_gift.tracker;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ConfigManagerTest {
    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Missing settings file is created with defaults")
    void defaultsAreCreated() {
        ConfigManager config = new ConfigManager(tempDir.resolve("settings.json"));

        assertNull(config.load());
        assertTrue(Files.exists(config.file()));
        TrackerSettings settings = config.settings();
        assertTrue(settings.isHudEnabled());
        assertTrue(settings.isRenderEnabled());
        assertEquals(100, settings.getAutosaveIntervalTicks());
        assertEquals(5, settings.getBackupIntervalMinutes());
        assertEquals(20, settings.getMaxBackups());
        assertFalse(Files.exists(tempDir.resolve("settings.json.tmp")));
    }

    @Test
    @DisplayName("Settings survive a save/load round trip")
    void saveAndReload() {
        ConfigManager config = new ConfigManager(tempDir.resolve("settings.json"));
        config.load();
        config.settings().setHudEnabled(false);
        config.settings().setRenderEnabled(false);
        config.settings().setAutosaveIntervalTicks(200);
        config.settings().setBackupIntervalMinutes(15);
        config.settings().setMaxBackups(7);
        assertTrue(config.save());

        ConfigManager reloaded = new ConfigManager(config.file());
        assertNull(reloaded.load());
        assertFalse(reloaded.settings().isHudEnabled());
        assertFalse(reloaded.settings().isRenderEnabled());
        assertEquals(200, reloaded.settings().getAutosaveIntervalTicks());
        assertEquals(15, reloaded.settings().getBackupIntervalMinutes());
        assertEquals(7, reloaded.settings().getMaxBackups());
    }

    @Test
    @DisplayName("Corrupt settings fall back to defaults and are rewritten")
    void corruptFileFallsBackToDefaults() throws IOException {
        Path file = tempDir.resolve("settings.json");
        Files.writeString(file, "{ this is not valid", StandardCharsets.UTF_8);
        ConfigManager config = new ConfigManager(file);

        String warning = config.load();

        assertNotNull(warning);
        assertTrue(config.settings().isHudEnabled());
        assertTrue(config.settings().isRenderEnabled());
        assertEquals(100, config.settings().getAutosaveIntervalTicks());

        ConfigManager reloaded = new ConfigManager(file);
        assertNull(reloaded.load(), "file must have been rewritten with defaults");
    }

    @Test
    @DisplayName("Out-of-range values are clamped and missing fields keep their defaults")
    void clampingAndMissingFields() throws IOException {
        Path file = tempDir.resolve("settings.json");
        Files.writeString(file, "{\"hudEnabled\":false,\"autosaveIntervalTicks\":1,\"backupIntervalMinutes\":-5,\"maxBackups\":0}",
                StandardCharsets.UTF_8);
        ConfigManager config = new ConfigManager(file);

        assertNull(config.load());
        TrackerSettings settings = config.settings();
        assertFalse(settings.isHudEnabled());
        assertTrue(settings.isRenderEnabled(), "missing field keeps default true");
        assertEquals(TrackerSettings.MIN_AUTOSAVE_TICKS, settings.getAutosaveIntervalTicks());
        assertEquals(TrackerSettings.MIN_BACKUP_MINUTES, settings.getBackupIntervalMinutes());
        assertEquals(TrackerSettings.MIN_BACKUPS, settings.getMaxBackups());

        Files.writeString(file, "{\"autosaveIntervalTicks\":999999999,\"backupIntervalMinutes\":999999999,\"maxBackups\":999999999}",
                StandardCharsets.UTF_8);
        assertNull(config.load());
        assertEquals(TrackerSettings.MAX_AUTOSAVE_TICKS, config.settings().getAutosaveIntervalTicks());
        assertEquals(TrackerSettings.MAX_BACKUP_MINUTES, config.settings().getBackupIntervalMinutes());
        assertEquals(TrackerSettings.MAX_BACKUPS_LIMIT, config.settings().getMaxBackups());
    }

    @Test
    @DisplayName("Non-object JSON in settings is rejected")
    void nonObjectJsonRejected() throws IOException {
        Path file = tempDir.resolve("settings.json");
        Files.writeString(file, "[1, 2, 3]", StandardCharsets.UTF_8);
        ConfigManager config = new ConfigManager(file);

        assertNotNull(config.load());
        assertTrue(config.settings().isHudEnabled());
    }
}
