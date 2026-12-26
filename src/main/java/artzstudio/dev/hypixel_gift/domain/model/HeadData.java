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

package artzstudio.dev.hypixel_gift.domain.model;

import artzstudio.dev.hypixel_gift.domain.identity.HeadIdentifier;

import java.time.Instant;
import java.time.format.DateTimeParseException;

/**
 * Persistent record for one tracked head. Instances are serialized to
 * {@code presents.json} with Gson, so field names are part of the file format.
 */
public final class HeadData {
    private String id;
    private String mapId;
    private int x;
    private int y;
    private int z;
    private String headType;
    private String textureId;
    private String profileName;
    private String profileId;
    private double[] box;
    private HeadState state;
    private String discoveredAt;
    private String foundAt;
    /**
     * {@code true} when the FOUND state was assigned automatically because the
     * head's texture matches a known gift pattern (see {@link GiftSignatures}),
     * {@code false} when a player confirmed it with a left click. Only
     * meaningful for {@link HeadState#FOUND}; removing a pattern reverts only
     * the auto-found records, never the manually confirmed ones.
     */
    private boolean autoFound;
    /**
     * Only meaningful for {@link HeadState#FOUND}: {@code true} when the player
     * collected the gift in collector mode (left click on the numbered box).
     * Collected gifts remain FOUND (confirmed) but are hidden from the collector
     * list and numbering until restored.
     */
    private boolean collected;
    private String collectedAt;

    /**
     * Required by Gson.
     */
    public HeadData() {
    }

    public HeadData(String id, String mapId, int x, int y, int z, String headType,
                    String textureId, String profileName, String profileId, double[] box,
                    HeadState state, String discoveredAt, String foundAt) {
        this(id, mapId, x, y, z, headType, textureId, profileName, profileId, box, state, discoveredAt, foundAt, false,
                false, null);
    }

    public HeadData(String id, String mapId, int x, int y, int z, String headType,
                    String textureId, String profileName, String profileId, double[] box,
                    HeadState state, String discoveredAt, String foundAt, boolean autoFound) {
        this(id, mapId, x, y, z, headType, textureId, profileName, profileId, box, state, discoveredAt, foundAt, autoFound,
                false, null);
    }

    public HeadData(String id, String mapId, int x, int y, int z, String headType,
                    String textureId, String profileName, String profileId, double[] box,
                    HeadState state, String discoveredAt, String foundAt, boolean autoFound,
                    boolean collected, String collectedAt) {
        this.id = id;
        this.mapId = mapId;
        this.x = x;
        this.y = y;
        this.z = z;
        this.headType = headType;
        this.textureId = textureId;
        this.profileName = profileName;
        this.profileId = profileId;
        this.box = HeadGeometry.normalizeBox(box, x, y, z);
        this.state = state;
        this.discoveredAt = discoveredAt;
        this.foundAt = foundAt;
        this.autoFound = autoFound;
        this.collected = collected;
        this.collectedAt = collectedAt;
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        return value;
    }

    private static Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        try {
            return Instant.parse(value);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getMapId() {
        return mapId;
    }

    public void setMapId(String mapId) {
        this.mapId = mapId;
    }

    public int getX() {
        return x;
    }

    public void setX(int x) {
        this.x = x;
    }

    public int getY() {
        return y;
    }

    public void setY(int y) {
        this.y = y;
    }

    public int getZ() {
        return z;
    }

    public void setZ(int z) {
        this.z = z;
    }

    public String getHeadType() {
        return headType;
    }

    public void setHeadType(String headType) {
        this.headType = headType;
    }

    public String getTextureId() {
        return textureId;
    }

    public void setTextureId(String textureId) {
        this.textureId = textureId;
    }

    public String getProfileName() {
        return profileName;
    }

    public void setProfileName(String profileName) {
        this.profileName = profileName;
    }

    public String getProfileId() {
        return profileId;
    }

    public void setProfileId(String profileId) {
        this.profileId = profileId;
    }

    public double[] getBox() {
        return box == null ? null : box.clone();
    }

    public void setBox(double[] box) {
        this.box = box == null ? null : box.clone();
    }

    public HeadState getState() {
        return state;
    }

    public void setState(HeadState state) {
        this.state = state;
    }

    public String getDiscoveredAt() {
        return discoveredAt;
    }

    public void setDiscoveredAt(String discoveredAt) {
        this.discoveredAt = discoveredAt;
    }

    public String getFoundAt() {
        return foundAt;
    }

    public void setFoundAt(String foundAt) {
        this.foundAt = foundAt;
    }

    public boolean isAutoFound() {
        return autoFound;
    }

    public void setAutoFound(boolean autoFound) {
        this.autoFound = autoFound;
    }

    public boolean isCollected() {
        return collected && state == HeadState.FOUND;
    }

    public void setCollected(boolean collected) {
        this.collected = collected;
    }

    public String getCollectedAt() {
        return collectedAt;
    }

    public void setCollectedAt(String collectedAt) {
        this.collectedAt = collectedAt;
    }

    public Instant collectedInstant() {
        return parseInstant(collectedAt);
    }

    public String positionKey() {
        return HeadIdentifier.positionKey(mapId, x, y, z);
    }

    public Instant discoveredInstant() {
        return parseInstant(discoveredAt);
    }

    public Instant foundInstant() {
        return parseInstant(foundAt);
    }

    /**
     * Checks the essential fields. Invalid records (hand-edited files, truncated
     * objects) are skipped on load instead of corrupting the whole registry.
     */
    public boolean isValid() {
        if (id == null || id.isBlank() || mapId == null || mapId.isBlank()) {
            return false;
        }

        if (headType == null || headType.isBlank() || state == null) {
            return false;
        }

        if (parseInstant(discoveredAt) == null) {
            return false;
        }

        if (foundAt != null && !foundAt.isBlank() && parseInstant(foundAt) == null) {
            return false;
        }

        if (collectedAt != null && !collectedAt.isBlank() && parseInstant(collectedAt) == null) {
            return false;
        }

        if (box == null) {
            return false;
        }

        for (double value : box) {
            if (!Double.isFinite(value)) {
                return false;
            }
        }

        return true;
    }

    /**
     * Normalizes nullable text fields and repairs a missing/invalid box.
     */
    public void sanitize() {
        textureId = blankToNull(textureId);
        profileName = blankToNull(profileName);
        profileId = blankToNull(profileId);
        foundAt = blankToNull(foundAt);
        collectedAt = blankToNull(collectedAt);
        if (state != HeadState.FOUND) {
            // Only FOUND records carry a found date, a found source or collection
            // data; discarding hides the gift, and restoring brings it back as
            // pending (LOCALIZED) without any of them.
            foundAt = null;
            autoFound = false;
            collected = false;
            collectedAt = null;
        } else if (!collected) {
            collectedAt = null;
        }

        if (headType != null) {
            headType = headType.trim();
        }

        box = HeadGeometry.normalizeBox(box, x, y, z);
    }

    public HeadData copy() {
        HeadData copy = new HeadData(id, mapId, x, y, z, headType, textureId, profileName, profileId,
                box == null ? null : box.clone(), state, discoveredAt, foundAt, autoFound, collected, collectedAt);
        return copy;
    }

    @Override
    public String toString() {
        return "HeadData{id='" + id + "', mapId='" + mapId + "', pos=[" + x + ", " + y + ", " + z
                + "], headType='" + headType + "', textureId='" + textureId + "', state=" + state
                + ", autoFound=" + autoFound + ", collected=" + collected + ", discoveredAt='" + discoveredAt
                + "', foundAt='" + foundAt + "', collectedAt='" + collectedAt + "'}";
    }
}
