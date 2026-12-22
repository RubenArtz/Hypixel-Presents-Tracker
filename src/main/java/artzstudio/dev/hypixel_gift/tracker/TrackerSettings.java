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

/**
 * User settings stored in {@code settings.json}. Field names are part of the
 * file format.
 */
public final class TrackerSettings {
    public static final int MIN_AUTOSAVE_TICKS = 20;
    public static final int MAX_AUTOSAVE_TICKS = 12_000;
    public static final int MIN_BACKUP_MINUTES = 0;
    public static final int MAX_BACKUP_MINUTES = 1_440;
    public static final int MIN_BACKUPS = 1;
    public static final int MAX_BACKUPS_LIMIT = 200;

    private boolean hudEnabled = true;
    private boolean renderEnabled = true;
    /**
     * When {@code true}, heads whose texture matches a known gift signature
     * (gift-textures.json) are marked FOUND (blue) automatically.
     */
    private boolean giftSignaturesEnabled = true;
    private int autosaveIntervalTicks = 100;
    private int backupIntervalMinutes = 5;
    private int maxBackups = 20;

    private static int clamp(int value, int min, int max) {
        return Math.clamp(value, min, max);
    }

    public boolean isHudEnabled() {
        return hudEnabled;
    }

    public void setHudEnabled(boolean hudEnabled) {
        this.hudEnabled = hudEnabled;
    }

    public boolean isRenderEnabled() {
        return renderEnabled;
    }

    public void setRenderEnabled(boolean renderEnabled) {
        this.renderEnabled = renderEnabled;
    }

    public boolean isGiftSignaturesEnabled() {
        return giftSignaturesEnabled;
    }

    public void setGiftSignaturesEnabled(boolean giftSignaturesEnabled) {
        this.giftSignaturesEnabled = giftSignaturesEnabled;
    }

    public int getAutosaveIntervalTicks() {
        return autosaveIntervalTicks;
    }

    public void setAutosaveIntervalTicks(int autosaveIntervalTicks) {
        this.autosaveIntervalTicks = autosaveIntervalTicks;
    }

    public int getBackupIntervalMinutes() {
        return backupIntervalMinutes;
    }

    public void setBackupIntervalMinutes(int backupIntervalMinutes) {
        this.backupIntervalMinutes = backupIntervalMinutes;
    }

    public int getMaxBackups() {
        return maxBackups;
    }

    public void setMaxBackups(int maxBackups) {
        this.maxBackups = maxBackups;
    }

    /**
     * Clamps out-of-range values coming from a hand-edited file.
     */
    public void sanitize() {
        autosaveIntervalTicks = clamp(autosaveIntervalTicks, MIN_AUTOSAVE_TICKS, MAX_AUTOSAVE_TICKS);
        backupIntervalMinutes = clamp(backupIntervalMinutes, MIN_BACKUP_MINUTES, MAX_BACKUP_MINUTES);
        maxBackups = clamp(maxBackups, MIN_BACKUPS, MAX_BACKUPS_LIMIT);
    }

    public long backupIntervalMillis() {
        return Math.max(0, backupIntervalMinutes) * 60_000L;
    }
}
