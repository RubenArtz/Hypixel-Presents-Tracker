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

package artzstudio.dev.hypixel_gift.domain.identity;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collection;
import java.util.UUID;

/**
 * Pure identification helpers: deterministic unique ids, position keys, head
 * types and skin-texture identifiers extracted from a profile's
 * {@code textures} property.
 */
public final class HeadIdentifier {
    public static final String ID_NAMESPACE = "presents-tracker";
    private static final String TEXTURES_PROPERTY = "textures";
    private static final String TEXTURE_URL_MARKER = "/texture/";
    private static final int MAX_TEXTURE_ID_LENGTH = 256;

    private HeadIdentifier() {
    }

    /**
     * Key that uniquely locates a head inside a map (one head per block position and map).
     */
    public static String positionKey(String mapId, int x, int y, int z) {
        return mapId + "@" + x + "," + y + "," + z;
    }

    /**
     * Deterministic UUID for a head. Re-detecting the same position on the same
     * map always yields the same id, which makes duplicates impossible across
     * restarts and re-scans.
     */
    public static String uniqueId(String mapId, int x, int y, int z) {
        String seed = ID_NAMESPACE + ":" + positionKey(mapId, x, y, z);
        return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8)).toString();
    }

    /**
     * Head type name for a block registry id, e.g. {@code minecraft:player_head} to {@code PLAYER}.
     */
    public static String headType(String blockId) {
        if (blockId == null || blockId.isBlank()) {
            return "UNKNOWN";
        }

        String path = blockId.trim();
        int colon = path.indexOf(':');
        if (colon >= 0) {
            path = path.substring(colon + 1);
        }

        return switch (path) {
            case "player_head", "player_wall_head" -> "PLAYER";
            case "skeleton_skull", "skeleton_wall_skull" -> "SKELETON";
            case "wither_skeleton_skull", "wither_skeleton_wall_skull" -> "WITHER_SKELETON";
            case "zombie_head", "zombie_wall_head" -> "ZOMBIE";
            case "creeper_head", "creeper_wall_head" -> "CREEPER";
            case "piglin_head", "piglin_wall_head" -> "PIGLIN";
            case "dragon_head", "dragon_wall_head" -> "DRAGON";
            default -> path.endsWith("_head") || path.endsWith("_skull") ? "CUSTOM" : "UNKNOWN";
        };
    }

    /**
     * Extracts the skin texture identifier from a game profile. Works for the
     * default Mojang skin URLs as well as for custom base64 textures used by
     * Hypixel event heads. Returns {@code null} when no texture is available.
     */
    public static String extractTextureId(GameProfile profile) {
        if (profile == null || profile.properties() == null) {
            return null;
        }

        Collection<Property> textures = profile.properties().get(TEXTURES_PROPERTY);
        if (textures.isEmpty()) {
            return null;
        }

        for (Property property : textures) {
            String id = extractTextureIdFromBase64(property.value());
            if (id != null) {
                return id;
            }
        }

        return null;
    }

    /**
     * Decodes the base64 {@code textures} property value
     * ({@code {"textures":{"SKIN":{"url":"..."}}}}) and returns the texture id.
     */
    public static String extractTextureIdFromBase64(String base64) {
        if (base64 == null || base64.isBlank()) {
            return null;
        }

        try {
            byte[] decoded = Base64.getDecoder().decode(base64.trim());
            String json = new String(decoded, StandardCharsets.UTF_8);
            JsonElement root = JsonParser.parseString(json);
            if (root == null || !root.isJsonObject()) {
                return null;
            }

            JsonObject rootObject = root.getAsJsonObject();
            JsonElement texturesElement = rootObject.get("textures");
            if (texturesElement == null || !texturesElement.isJsonObject()) {
                return null;
            }

            JsonElement skinElement = texturesElement.getAsJsonObject().get("SKIN");
            if (skinElement == null || !skinElement.isJsonObject()) {
                return null;
            }

            JsonElement urlElement = skinElement.getAsJsonObject().get("url");
            if (urlElement == null || !urlElement.isJsonPrimitive()) {
                return null;
            }

            return textureIdFromUrl(urlElement.getAsString());
        } catch (RuntimeException exception) {
            // Invalid base64, invalid JSON or unexpected structure: no texture id.
            return null;
        }
    }

    /**
     * Turns a skin URL into a stable texture identifier. For the usual
     * {@code http://textures.minecraft.net/texture/<hash>} URL the hash is
     * returned; for custom URLs the last path segment is used.
     */
    public static String textureIdFromUrl(String url) {
        if (url == null) {
            return null;
        }

        String normalized = url.trim();
        if (normalized.isEmpty()) {
            return null;
        }

        int query = normalized.indexOf('?');
        if (query >= 0) {
            normalized = normalized.substring(0, query);
        }

        int fragment = normalized.indexOf('#');
        if (fragment >= 0) {
            normalized = normalized.substring(0, fragment);
        }

        int marker = normalized.indexOf(TEXTURE_URL_MARKER);
        String tail;
        if (marker >= 0) {
            tail = normalized.substring(marker + TEXTURE_URL_MARKER.length());
        } else {
            while (normalized.endsWith("/")) {
                normalized = normalized.substring(0, normalized.length() - 1);
            }

            int slash = normalized.lastIndexOf('/');
            tail = slash >= 0 ? normalized.substring(slash + 1) : normalized;
        }

        // For standard /texture/<hash> URLs the first non-empty segment is the hash.
        // For other URLs the last non-empty segment is used so trailing slashes are ignored.
        boolean textureHostUrl = marker >= 0;
        String candidate = null;
        for (String segment : tail.split("/")) {
            if (!segment.isEmpty()) {
                candidate = segment;
                if (textureHostUrl) {
                    break;
                }
            }
        }

        if (candidate == null || candidate.length() > MAX_TEXTURE_ID_LENGTH) {
            return null;
        }

        return candidate;
    }
}
