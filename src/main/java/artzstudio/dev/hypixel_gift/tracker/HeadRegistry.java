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

import java.time.Instant;
import java.util.*;

/**
 * In-memory registry of every tracked head, indexed by unique id, by
 * map+position (for duplicate-free clicks) and by map (for rendering, HUD and
 * the admin screen). All mutation methods bump {@link #version()} so callers can
 * cheaply detect changes and rebuild their render/HUD caches instead of
 * searching the registry every frame.
 */
public final class HeadRegistry {
    private final LinkedHashMap<String, HeadData> recordsById = new LinkedHashMap<>();
    private final HashMap<String, String> idByPositionKey = new HashMap<>();
    private final HashMap<String, LinkedHashSet<String>> idsByMap = new HashMap<>();
    private long version;

    /**
     * Marks an existing pending record as an automatically detected gift.
     */
    private static void markAutoFound(HeadData record, Instant now) {
        record.setState(HeadState.FOUND);
        record.setFoundAt(now.toString());
        record.setAutoFound(true);
        record.setCollected(false);
        record.setCollectedAt(null);
    }

    private static boolean updateMetadata(HeadData record, DetectedHead detected) {
        boolean changed = false;

        if (isUseful(detected.headType()) && !detected.headType().equals(record.getHeadType())) {
            record.setHeadType(detected.headType());
            changed = true;
        }

        if (detected.textureId() != null && !detected.textureId().equals(record.getTextureId())) {
            record.setTextureId(detected.textureId());
            changed = true;
        }

        if (detected.profileName() != null && !detected.profileName().equals(record.getProfileName())) {
            record.setProfileName(detected.profileName());
            changed = true;
        }

        if (detected.profileId() != null && !detected.profileId().equals(record.getProfileId())) {
            record.setProfileId(detected.profileId());
            changed = true;
        }

        double[] newBox = detected.boxOrFallback();
        if (!Arrays.equals(newBox, record.getBox())) {
            record.setBox(newBox);
            changed = true;
        }

        return changed;
    }

    private static void mergeInto(HeadData existing, HeadData incoming, Instant now) {
        // FOUND is sticky: import can upgrade LOCALIZED (or DISCARDED) to FOUND and
        // never downgrades FOUND. Non-FOUND imports keep the local state, so a
        // LOCALIZED copy can neither resurrect a discarded head nor undo a discard.
        if (incoming.getState() == HeadState.FOUND) {
            if (existing.getState() != HeadState.FOUND) {
                existing.setState(HeadState.FOUND);
                existing.setAutoFound(incoming.isAutoFound());
                existing.setCollected(incoming.isCollected());
                existing.setCollectedAt(incoming.isCollected() ? incoming.getCollectedAt() : null);
                String foundAt = incoming.foundInstant() != null ? incoming.getFoundAt() : now.toString();
                existing.setFoundAt(earliestInstantString(existing.getFoundAt(), foundAt, now));
            } else {
                // A manually confirmed gift in either copy wins over an auto-detected one.
                if (!incoming.isAutoFound() && existing.isAutoFound()) {
                    existing.setAutoFound(false);
                }
                if (existing.foundInstant() == null) {
                    String foundAt = incoming.foundInstant() != null ? incoming.getFoundAt() : now.toString();
                    existing.setFoundAt(foundAt);
                } else if (incoming.foundInstant() != null && incoming.foundInstant().isBefore(existing.foundInstant())) {
                    existing.setFoundAt(incoming.getFoundAt());
                }
                // Collected progress is sticky: once either copy was collected, the
                // merged record stays collected and keeps the earliest collected date.
                if (incoming.isCollected()) {
                    if (!existing.isCollected()) {
                        existing.setCollected(true);
                        existing.setCollectedAt(incoming.getCollectedAt());
                    } else if (incoming.collectedInstant() != null
                            && (existing.collectedInstant() == null || incoming.collectedInstant().isBefore(existing.collectedInstant()))) {
                        existing.setCollectedAt(incoming.getCollectedAt());
                    }
                }
            }
        } else if (existing.getState() == HeadState.FOUND && existing.foundInstant() == null) {
            existing.setFoundAt(now.toString());
        }

        existing.setDiscoveredAt(earliestInstantString(existing.getDiscoveredAt(), incoming.getDiscoveredAt(), now));

        boolean existingUnknownType = existing.getHeadType() == null || existing.getHeadType().isBlank()
                || HeadType.UNKNOWN.name().equals(existing.getHeadType());
        if (existingUnknownType && isUseful(incoming.getHeadType())) {
            existing.setHeadType(incoming.getHeadType());
        }

        if (existing.getTextureId() == null && incoming.getTextureId() != null) {
            existing.setTextureId(incoming.getTextureId());
        }

        if (existing.getProfileName() == null && incoming.getProfileName() != null) {
            existing.setProfileName(incoming.getProfileName());
        }

        if (existing.getProfileId() == null && incoming.getProfileId() != null) {
            existing.setProfileId(incoming.getProfileId());
        }

        if (!HeadGeometry.isValidBox(existing.getBox()) && HeadGeometry.isValidBox(incoming.getBox())) {
            existing.setBox(incoming.getBox());
        }
    }

    private static boolean isUseful(String headType) {
        return headType != null && !headType.isBlank();
    }

    private static String earliestInstantString(String first, String second, Instant fallback) {
        Instant a = parseInstant(first);
        Instant b = parseInstant(second);

        if (a == null && b == null) {
            return fallback.toString();
        }

        if (a == null) {
            return b.toString();
        }

        if (b == null) {
            return a.toString();
        }

        return (a.isBefore(b) ? a : b).toString();
    }

    private static Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        try {
            return Instant.parse(value);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    public long version() {
        return version;
    }

    public int size() {
        return recordsById.size();
    }

    public boolean isEmpty() {
        return recordsById.isEmpty();
    }

    /**
     * Removes every record and bumps the version.
     */
    public void clear() {
        recordsById.clear();
        idByPositionKey.clear();
        idsByMap.clear();
        version++;
    }

    /**
     * Adds a record loaded from disk or import. Returns {@code false} when the
     * record is invalid or duplicates an already registered map+position.
     */
    public boolean loadRecord(HeadData raw) {
        if (raw == null || !raw.isValid()) {
            return false;
        }

        HeadData data = raw.copy();
        data.sanitize();

        String positionKey = data.positionKey();
        if (idByPositionKey.containsKey(positionKey)) {
            return false;
        }

        if (recordsById.containsKey(data.getId())) {
            // Corrupt file with a duplicated id at another position: derive a fresh deterministic id.
            String replacement = HeadIdentifier.uniqueId(data.getMapId(), data.getX(), data.getY(), data.getZ());
            if (recordsById.containsKey(replacement)) {
                return false;
            }

            data.setId(replacement);
        }

        index(data);
        version++;
        return true;
    }

    /**
     * Detection refresh used by the detector.
     *
     * <p>Heads are no longer registered just for being detected: a new head is
     * only stored when its texture matches a known gift signature
     * ({@code knownGiftTexture}), in which case it becomes FOUND (blue box,
     * {@code autoFound = true}) right away. Heads that do not match a pattern
     * stay untracked until the player clicks them (left click marks a real
     * gift, right click discards) or a pattern matches them later.</p>
     *
     * <p>Already registered heads only get their metadata refreshed: a
     * DISCARDED head stays hidden, a FOUND head stays found, and a legacy
     * LOCALIZED head is upgraded to FOUND when its texture now matches a
     * pattern. No duplicate is ever created.</p>
     *
     * @return {@code true} when the registry changed (new gift record,
     * metadata update or automatic upgrade to FOUND), which also bumps
     * {@link #version()}
     */
    public boolean registerFromDetection(DetectedHead detected, Instant now, boolean knownGiftTexture) {
        if (detected == null) {
            return false;
        }
        Objects.requireNonNull(now, "now");

        HeadData record = findRecord(detected);
        if (record != null) {
            boolean changed = updateMetadata(record, detected);
            if (knownGiftTexture && record.getState() == HeadState.LOCALIZED) {
                markAutoFound(record, now);
                changed = true;
            }
            if (changed) {
                version++;
                return true;
            }
            return false;
        }

        if (!knownGiftTexture) {
            // Plain heads are not tracked automatically anymore: only clicks
            // (or a matching gift pattern) create records.
            return false;
        }

        createRecord(detected, HeadState.FOUND, now.toString(), now.toString(), true);
        version++;
        return true;
    }

    /**
     * Applies a left click on a detected head ("this is a real gift").
     *
     * <p>A legacy LOCALIZED (hidden pending) or DISCARDED head becomes FOUND
     * (blue box) and stores the found date. Clicking an unknown head creates it
     * directly as FOUND. Further clicks on a FOUND head keep it FOUND and never
     * create a new record; clicking an auto-found head confirms it as manually
     * found ({@code autoFound = false}) so removing a gift pattern will not
     * revert it.</p>
     */
    public ClickResult applyClick(DetectedHead detected, Instant now) {
        Objects.requireNonNull(detected, "detected");
        Objects.requireNonNull(now, "now");

        HeadData record = findRecord(detected);
        if (record == null) {
            HeadData created = createRecord(detected, HeadState.FOUND, now.toString(), now.toString(), false);
            version++;
            return new ClickResult(created, ClickOutcome.FOUND);
        }

        boolean becameFound = false;
        boolean changed = false;
        if (record.getState() != HeadState.FOUND) {
            record.setState(HeadState.FOUND);
            record.setFoundAt(now.toString());
            record.setAutoFound(false);
            record.setCollected(false);
            record.setCollectedAt(null);
            becameFound = true;
            changed = true;
        } else if (record.isAutoFound()) {
            // A click on an automatically found gift confirms it manually.
            record.setAutoFound(false);
            changed = true;
        }

        if (updateMetadata(record, detected)) {
            changed = true;
        }
        if (changed) {
            version++;
        }

        return new ClickResult(record, becameFound ? ClickOutcome.FOUND : ClickOutcome.ALREADY_FOUND);
    }

    /**
     * Toggles the "not a real gift" mark (discard / restore).
     *
     * <p>LOCALIZED or FOUND becomes DISCARDED: the box disappears, the head is
     * excluded from the HUD counts and the record stays in the file so the next
     * automatic scan does not bring it back. A DISCARDED head is restored as
     * LOCALIZED (legacy pending, hidden), unless its texture matches a known
     * gift pattern. An unknown head is stored directly as DISCARDED.</p>
     *
     * <p>This overload ignores gift patterns: restoring always returns a
     * hidden pending head.</p>
     */
    public ClickResult applyUnmark(DetectedHead detected, Instant now) {
        return applyUnmark(detected, now, false);
    }

    // ------------------------------------------------------- collector mode

    /**
     * Discard/restore toggle with gift-pattern awareness.
     *
     * <p>Discarding always hides the head. Restoring a DISCARDED head returns
     * it to FOUND (auto, blue box) when {@code knownGiftTexture} is
     * {@code true}, because its texture matches a known gift pattern and the
     * automatic detection would upgrade it again anyway; otherwise it returns
     * as LOCALIZED (legacy pending, hidden) so a later pattern match can still
     * promote it.</p>
     */
    public ClickResult applyUnmark(DetectedHead detected, Instant now, boolean knownGiftTexture) {
        Objects.requireNonNull(detected, "detected");
        Objects.requireNonNull(now, "now");

        HeadData record = findRecord(detected);
        if (record == null) {
            HeadData created = createRecord(detected, HeadState.DISCARDED, now.toString(), null, false);
            version++;
            return new ClickResult(created, ClickOutcome.DISCARDED);
        }

        ClickOutcome outcome;
        if (record.getState() == HeadState.DISCARDED) {
            record.setCollected(false);
            record.setCollectedAt(null);
            if (knownGiftTexture) {
                record.setState(HeadState.FOUND);
                record.setFoundAt(now.toString());
                record.setAutoFound(true);
                outcome = ClickOutcome.RESTORED_FOUND;
            } else {
                record.setState(HeadState.LOCALIZED);
                record.setFoundAt(null);
                record.setAutoFound(false);
                outcome = ClickOutcome.RESTORED;
            }
        } else {
            record.setState(HeadState.DISCARDED);
            record.setFoundAt(null);
            record.setAutoFound(false);
            record.setCollected(false);
            record.setCollectedAt(null);
            outcome = ClickOutcome.DISCARDED;
        }

        updateMetadata(record, detected);
        version++;

        return new ClickResult(record, outcome);
    }

    /**
     * Collector mode: marks an already confirmed gift ({@code FOUND}) as
     * collected. The record stays {@code FOUND} and keeps its found date, but
     * it is no longer numbered or drawn in collector mode. Pending
     * ({@code LOCALIZED}) or discarded heads are never confirmed here.
     */
    public CollectResult markCollected(DetectedHead detected, Instant now) {
        Objects.requireNonNull(detected, "detected");
        Objects.requireNonNull(now, "now");

        HeadData record = findRecord(detected);
        if (record == null || record.getState() != HeadState.FOUND) {
            return new CollectResult(record, CollectOutcome.NOT_CONFIRMED);
        }

        boolean changed = updateMetadata(record, detected);
        if (record.isCollected()) {
            if (changed) {
                version++;
            }
            return new CollectResult(record, CollectOutcome.ALREADY_COLLECTED);
        }

        record.setCollected(true);
        record.setCollectedAt(now.toString());
        version++;
        return new CollectResult(record, CollectOutcome.COLLECTED);
    }

    /**
     * Collector mode: left click semantics for a confirmed gift — collects it
     * when pending, does nothing when already collected and never downgrades
     * an unconfirmed head.
     */
    public CollectResult collect(DetectedHead detected, Instant now) {
        return markCollected(detected, now);
    }

    /**
     * Marks as FOUND (blue box, auto) every pending LOCALIZED record whose
     * texture matches one of the known gift signatures. FOUND and DISCARDED
     * records are never touched: a manually discarded head stays hidden and a
     * confirmed gift stays confirmed.
     *
     * @return how many records were upgraded; the version is bumped when at
     * least one changed
     */
    public int applyGiftSignatures(GiftSignatures signatures, Instant now) {
        Objects.requireNonNull(signatures, "signatures");
        Objects.requireNonNull(now, "now");

        int upgraded = 0;
        for (HeadData record : recordsById.values()) {
            if (record.getState() == HeadState.LOCALIZED && signatures.matches(record.getTextureId())) {
                markAutoFound(record, now);
                upgraded++;
            }
        }

        if (upgraded > 0) {
            version++;
        }
        return upgraded;
    }

    /**
     * Reverts the records that were marked FOUND only because of the given gift
     * texture ({@code autoFound == true}) back to LOCALIZED (white box,
     * pending). Manually confirmed FOUND records, discarded heads and other
     * textures are untouched.
     *
     * @return how many records were reverted; the version is bumped when at
     * least one changed
     */
    public int revertAutoFound(String textureId) {
        String normalized = GiftSignatures.normalizeTextureId(textureId);
        if (normalized == null) {
            return 0;
        }

        int reverted = 0;
        for (HeadData record : recordsById.values()) {
            if (record.getState() == HeadState.FOUND && record.isAutoFound()
                    && normalized.equals(GiftSignatures.normalizeTextureId(record.getTextureId()))) {
                record.setState(HeadState.LOCALIZED);
                record.setFoundAt(null);
                record.setAutoFound(false);
                record.setCollected(false);
                record.setCollectedAt(null);
                reverted++;
            }
        }

        if (reverted > 0) {
            version++;
        }
        return reverted;
    }

    /**
     * Refreshes metadata (texture, profile, box) of an already registered head
     * when it is detected again. Never creates records and never changes state.
     */
    public boolean updateMetadataFromDetection(DetectedHead detected) {
        if (detected == null) {
            return false;
        }

        String id = idByPositionKey.get(detected.positionKey());
        if (id == null) {
            return false;
        }

        HeadData record = recordsById.get(id);
        if (record == null) {
            return false;
        }

        if (updateMetadata(record, detected)) {
            version++;
            return true;
        }

        return false;
    }

    /**
     * Resets only the records that belong to {@code mapId}. Returns how many were removed.
     */
    public int resetMap(String mapId) {
        if (mapId == null) {
            return 0;
        }

        LinkedHashSet<String> ids = idsByMap.remove(mapId);
        if (ids == null || ids.isEmpty()) {
            return 0;
        }

        int removed = 0;
        for (String id : ids) {
            HeadData record = recordsById.remove(id);
            if (record != null) {
                idByPositionKey.remove(record.positionKey());
                removed++;
            }
        }

        if (removed > 0) {
            version++;
        }

        return removed;
    }

    public boolean removeRecord(String id) {
        if (id == null) {
            return false;
        }

        HeadData record = recordsById.remove(id);
        if (record == null) {
            return false;
        }

        idByPositionKey.remove(record.positionKey());
        LinkedHashSet<String> ids = idsByMap.get(record.getMapId());
        if (ids != null) {
            ids.remove(id);
            if (ids.isEmpty()) {
                idsByMap.remove(record.getMapId());
            }
        }

        version++;
        return true;
    }

    /**
     * Merges imported records into the registry without ever creating
     * duplicates or downgrading a FOUND head back to LOCALIZED/DISCARDED.
     * Existing records keep their identity and state (unless upgraded to FOUND);
     * missing metadata is filled from the imported copy. New records are added
     * with the state they carry in the import (including DISCARDED).
     */
    public MergeResult mergeRecords(Collection<HeadData> imported, Instant now) {
        Objects.requireNonNull(now, "now");

        int added = 0;
        int updated = 0;
        int skipped = 0;

        if (imported != null) {
            for (HeadData raw : imported) {
                if (raw == null || !raw.isValid()) {
                    skipped++;
                    continue;
                }

                HeadData incoming = raw.copy();
                incoming.sanitize();

                HeadData existing = findAt(incoming.getMapId(), incoming.getX(), incoming.getY(), incoming.getZ());
                if (existing != null) {
                    mergeInto(existing, incoming, now);
                    updated++;
                    continue;
                }

                String id = incoming.getId();
                if (id == null || id.isBlank() || recordsById.containsKey(id)) {
                    id = HeadIdentifier.uniqueId(incoming.getMapId(), incoming.getX(), incoming.getY(), incoming.getZ());
                    incoming.setId(id);
                }

                if (recordsById.containsKey(incoming.getId())) {
                    skipped++;
                    continue;
                }

                index(incoming);
                added++;
            }
        }

        if (added > 0 || updated > 0) {
            version++;
        }

        return new MergeResult(added, updated, skipped);
    }

    public HeadData getById(String id) {
        return id == null ? null : recordsById.get(id);
    }

    public HeadData findAt(String mapId, int x, int y, int z) {
        if (mapId == null) {
            return null;
        }

        String id = idByPositionKey.get(HeadIdentifier.positionKey(mapId, x, y, z));
        return id == null ? null : recordsById.get(id);
    }

    public boolean hasRecordAt(String mapId, int x, int y, int z) {
        return findAt(mapId, x, y, z) != null;
    }

    /**
     * Records of one map in insertion order.
     */
    public List<HeadData> recordsForMap(String mapId) {
        if (mapId == null) {
            return List.of();
        }

        LinkedHashSet<String> ids = idsByMap.get(mapId);
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }

        List<HeadData> result = new ArrayList<>(ids.size());
        for (String id : ids) {
            HeadData record = recordsById.get(id);
            if (record != null) {
                result.add(record);
            }
        }

        return Collections.unmodifiableList(result);
    }

    /**
     * Snapshot of every record in insertion order.
     */
    public List<HeadData> allRecords() {
        return List.copyOf(recordsById.values());
    }

    /**
     * Sorted list of every map id that currently has at least one record.
     */
    public List<String> mapIds() {
        List<String> ids = new ArrayList<>(idsByMap.keySet());
        Collections.sort(ids);
        return ids;
    }

    public HeadStats statsForMap(String mapId) {
        if (mapId == null) {
            return HeadStats.EMPTY;
        }

        LinkedHashSet<String> ids = idsByMap.get(mapId);
        if (ids == null || ids.isEmpty()) {
            return HeadStats.EMPTY;
        }

        int found = 0;
        int localized = 0;
        for (String id : ids) {
            HeadData record = recordsById.get(id);
            if (record != null && record.getState().isVisible()) {
                localized++;
                if (record.getState() == HeadState.FOUND) {
                    found++;
                }
            }
        }

        return HeadStats.of(localized, found);
    }

    public HeadStats statsForAllMaps() {
        int found = 0;
        int localized = 0;
        for (HeadData record : recordsById.values()) {
            if (!record.getState().isVisible()) {
                continue;
            }
            localized++;
            if (record.getState() == HeadState.FOUND) {
                found++;
            }
        }

        return HeadStats.of(localized, found);
    }

    private HeadData findRecord(DetectedHead detected) {
        String existingId = idByPositionKey.get(detected.positionKey());
        return existingId == null ? null : recordsById.get(existingId);
    }

    private HeadData createRecord(DetectedHead detected, HeadState state, String discoveredAt, String foundAt,
                                  boolean autoFound) {
        HeadData created = new HeadData(
                HeadIdentifier.uniqueId(detected.mapId(), detected.x(), detected.y(), detected.z()),
                detected.mapId(), detected.x(), detected.y(), detected.z(),
                detected.headType(), detected.textureId(), detected.profileName(), detected.profileId(),
                detected.boxOrFallback(), state, discoveredAt, foundAt, autoFound);
        created.sanitize();
        index(created);
        return created;
    }

    private void index(HeadData data) {
        recordsById.put(data.getId(), data);
        idByPositionKey.put(data.positionKey(), data.getId());
        idsByMap.computeIfAbsent(data.getMapId(), key -> new LinkedHashSet<>()).add(data.getId());
    }

    public enum ClickOutcome {
        /**
         * The head is now marked as a real gift (FOUND, blue box).
         */
        FOUND,
        /**
         * The head was already FOUND; nothing changes and no duplicate is created.
         */
        ALREADY_FOUND,
        /**
         * The head was hidden as "not a real gift" (DISCARDED, no box).
         */
        DISCARDED,
        /**
         * A discarded head was restored to legacy pending (LOCALIZED, hidden).
         */
        RESTORED,
        /**
         * A discarded head whose texture is a known gift pattern was restored as FOUND (blue box).
         */
        RESTORED_FOUND
    }

    /**
     * Outcome of the collector-mode left click.
     */
    public enum CollectOutcome {
        /**
         * A confirmed gift was marked as collected (number hidden from collector mode).
         */
        COLLECTED,
        /**
         * The gift was already collected; nothing changes.
         */
        ALREADY_COLLECTED,
        /**
         * The aimed head is unknown or not confirmed as a real gift yet.
         */
        NOT_CONFIRMED
    }

    public record ClickResult(HeadData record, ClickOutcome outcome) {
    }

    public record CollectResult(HeadData record, CollectOutcome outcome) {
    }

    public record MergeResult(int added, int updated, int skipped) {
        public int changed() {
            return added + updated;
        }
    }
}
