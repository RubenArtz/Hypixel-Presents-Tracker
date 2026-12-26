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

import artzstudio.dev.hypixel_gift.HypixelGift;
import artzstudio.dev.hypixel_gift.config.ConfigManager;
import artzstudio.dev.hypixel_gift.config.TrackerSettings;
import artzstudio.dev.hypixel_gift.domain.model.HeadData;
import artzstudio.dev.hypixel_gift.domain.model.HeadState;
import artzstudio.dev.hypixel_gift.domain.tracking.HeadRegistry;
import artzstudio.dev.hypixel_gift.patterns.GiftSignatures;
import artzstudio.dev.hypixel_gift.persistence.PersistenceManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Application service that coordinates the tracker registry with its
 * persistence, settings and gift-pattern storage. It contains no Minecraft
 * dependencies so the full load/save/reset flow stays testable with plain
 * Java.
 */
public final class TrackerService {
    private static final Logger LOGGER = LoggerFactory.getLogger(HypixelGift.MOD_ID);

    private final Path baseDir;
    private final Clock clock;
    private final HeadRegistry registry = new HeadRegistry();
    private final PersistenceManager persistence;
    private final ConfigManager config;
    private final GiftSignatures giftSignatures;

    private String startupWarning;
    private long lastSavedVersion;
    private int tickCounter;

    public TrackerService(Path baseDir) {
        this(baseDir, Clock.systemUTC());
    }

    public TrackerService(Path baseDir, Clock clock) {
        this.baseDir = Objects.requireNonNull(baseDir, "baseDir");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.persistence = new PersistenceManager(baseDir, clock);
        this.config = new ConfigManager(persistence.settingsFile());
        this.giftSignatures = new GiftSignatures(persistence.giftSignaturesFile());
    }

    /**
     * Loads settings, gift patterns and tracked records, then applies gift
     * signature migrations and auto-marking in the established order. Startup
     * problems are collected and exposed by {@link #startupWarning()}.
     */
    public void load() {
        startupWarning = null;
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
                LOGGER.warn("Presents Tracker could not save gift-textures.json while migrating FOUND textures");
            }
        }

        int autoMarkedAtStartup = 0;
        if (config.settings().isGiftSignaturesEnabled()) {
            autoMarkedAtStartup = registry.applyGiftSignatures(giftSignatures, clock.instant());
        }
        lastSavedVersion = versionAfterLoad;
        if (autoMarkedAtStartup > 0 && !saveNow("signatures at startup")) {
            problems.add("could not save presents.json after marking " + autoMarkedAtStartup
                    + " head(s) by texture pattern; autosave will retry");
        }

        if (!problems.isEmpty()) {
            startupWarning = String.join("; ", problems);
            LOGGER.warn("Presents Tracker startup problems: {}", startupWarning);
        }

        LOGGER.info("Presents Tracker loaded {} head(s) from {} map(s) in {} ({} gift pattern(s), {} auto-marked by texture)",
                accepted, registry.mapIds().size(), baseDir, giftSignatures.size(), autoMarkedAtStartup);
    }

    public String startupWarning() {
        return startupWarning;
    }

    public HeadRegistry registry() {
        return registry;
    }

    public TrackerSettings settings() {
        return config.settings();
    }

    public GiftSignatures giftSignatures() {
        return giftSignatures;
    }

    public void setHudEnabled(boolean enabled) {
        config.settings().setHudEnabled(enabled);
        config.save();
    }

    /**
     * Client tick hook: triggers autosave every configured interval while the
     * registry has unsaved changes.
     */
    public void onTick() {
        tickCounter++;
        if (registry.version() != lastSavedVersion) {
            int interval = Math.max(1, config.settings().getAutosaveIntervalTicks());
            if (tickCounter % interval == 0) {
                saveNow("autosave");
            }
        }
    }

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
            LOGGER.debug("Presents Tracker saved {} record(s) ({})", registry.size(), reason);
        } else {
            LOGGER.error("Presents Tracker could not save presents.json ({}); autosave will retry", reason);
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
                        .withZone(ZoneOffset.UTC).format(clock.instant());
                archive = persistence.backupsDir().resolve("presents-before-reset-" + stamp + ".json");
                Files.copy(data, archive, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            LOGGER.error("Presents Tracker could not archive presents.json before resetting", exception);
            return new ResetResult(0, null, false, exception.getMessage());
        }

        int removed = registry.size();
        for (String mapId : new ArrayList<>(registry.mapIds())) {
            registry.resetMap(mapId);
        }
        boolean saved = saveNow("reset all tracking");
        return new ResetResult(removed, archive, saved, null);
    }

    /**
     * Result of {@link #resetAllTracking()}: how many records were removed, the
     * archive written before clearing, whether the empty registry was saved and
     * an error message when the archive could not be created.
     */
    public record ResetResult(int removed, Path archive, boolean saved, String error) {
    }
}
