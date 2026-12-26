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

import artzstudio.dev.hypixel_gift.domain.model.*;

import java.time.Instant;
import java.util.Arrays;

/**
 * Pure state and metadata mutations applied to {@link HeadData} instances by
 * {@link HeadRegistry}.
 */
final class RecordMutations {
    private RecordMutations() {
    }

    /**
     * Marks an existing pending record as an automatically detected gift.
     */
    static void markAutoFound(HeadData record, Instant now) {
        record.setState(HeadState.FOUND);
        record.setFoundAt(now.toString());
        record.setAutoFound(true);
        record.setCollected(false);
        record.setCollectedAt(null);
    }

    static boolean updateMetadata(HeadData record, DetectedHead detected) {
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

    static void mergeInto(HeadData existing, HeadData incoming, Instant now) {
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
}
