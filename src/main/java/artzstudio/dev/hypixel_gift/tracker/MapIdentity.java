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
 * Builds stable map/world identifiers. Records are partitioned by these ids so
 * the same coordinates on two maps never collide and resetting one map never
 * touches another map.
 *
 * <ul>
 *   <li>Singleplayer: {@code singleplayer:<world folder>|<dimension>}</li>
 *   <li>Multiplayer: {@code server:<ip>|<sidebar title or default>|<dimension>}</li>
 * </ul>
 *
 * <p>On Hypixel the scoreboard sidebar carries the current game/mode title, so
 * it is used as a human readable and stable map discriminator per server.</p>
 */
public final class MapIdentity {
    public static final String SINGLEPLAYER_PREFIX = "singleplayer:";
    public static final String SERVER_PREFIX = "server:";
    public static final String DEFAULT_TITLE = "default";
    public static final int MAX_TITLE_LENGTH = 48;

    private MapIdentity() {
    }

    public static String singleplayer(String worldFolder, String dimension) {
        return SINGLEPLAYER_PREFIX + sanitizeWorldFolder(worldFolder) + "|" + sanitizeDimension(dimension);
    }

    public static String multiplayer(String serverIp, String sidebarTitle, String dimension) {
        return SERVER_PREFIX + sanitizeIp(serverIp) + "|" + normalizeSidebarTitle(sidebarTitle) + "|"
                + sanitizeDimension(dimension);
    }

    /**
     * Removes Minecraft formatting codes (§x), collapses whitespace and limits the length.
     */
    public static String normalizeSidebarTitle(String title) {
        if (title == null) {
            return DEFAULT_TITLE;
        }

        StringBuilder builder = new StringBuilder(title.length());
        for (int i = 0; i < title.length(); i++) {
            char current = title.charAt(i);
            if (current == '§') {
                // Skip the formatting code character that follows the section sign.
                i++;
                continue;
            }

            builder.append(current);
        }

        String collapsed = builder.toString().replaceAll("\\s+", " ").trim();
        if (collapsed.isEmpty()) {
            return DEFAULT_TITLE;
        }

        if (collapsed.length() > MAX_TITLE_LENGTH) {
            collapsed = collapsed.substring(0, MAX_TITLE_LENGTH).trim();
        }

        return collapsed.isEmpty() ? DEFAULT_TITLE : collapsed;
    }

    /**
     * Short human readable label for a map id, used by the admin screen and
     * messages: {@code "Housing (1) · minecraft:overworld"},
     * {@code "My World · minecraft:overworld"} or the raw id when it has an
     * unknown shape.
     */
    public static String describe(String mapId) {
        if (mapId == null || mapId.isBlank()) {
            return "-";
        }

        if (mapId.startsWith(SERVER_PREFIX)) {
            String[] parts = mapId.substring(SERVER_PREFIX.length()).split("\\|", 3);
            if (parts.length == 3) {
                return parts[1] + " · " + parts[2];
            }
            if (parts.length == 2) {
                return parts[1];
            }
            return parts[0];
        }

        if (mapId.startsWith(SINGLEPLAYER_PREFIX)) {
            String[] parts = mapId.substring(SINGLEPLAYER_PREFIX.length()).split("\\|", 2);
            if (parts.length == 2) {
                return parts[0] + " · " + parts[1];
            }
            return parts[0];
        }

        return mapId;
    }

    public static String sanitizeIp(String serverIp) {
        return sanitizePart(serverIp, "unknown");
    }

    public static String sanitizeWorldFolder(String worldFolder) {
        return sanitizePart(worldFolder, "world");
    }

    public static String sanitizeDimension(String dimension) {
        return sanitizePart(dimension, "unknown");
    }

    private static String sanitizePart(String value, String fallback) {
        if (value == null) {
            return fallback;
        }

        String cleaned = value.trim().replace('|', '_').replace('@', '_').replaceAll("\\s+", " ");
        if (cleaned.isEmpty()) {
            return fallback;
        }

        return cleaned;
    }
}
