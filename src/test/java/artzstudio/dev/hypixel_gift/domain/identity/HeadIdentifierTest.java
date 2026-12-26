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

import com.google.common.collect.HashMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class HeadIdentifierTest {
    private static final String SKIN_URL = "http://textures.minecraft.net/texture/0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    private static String base64(String json) {
        return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    private static GameProfile profileWithTexture(String textureBase64) {
        // PropertyMap copies its input into an immutable map, so fill the multimap first.
        HashMultimap<String, Property> raw = HashMultimap.create();
        raw.put("textures", new Property("textures", textureBase64));
        return new GameProfile(UUID.fromString("11111111-2222-3333-4444-555555555555"), "PresentHunter", new PropertyMap(raw));
    }

    @Test
    @DisplayName("Block ids map to specific head types, including wall variants")
    void headTypesFromBlockIds() {
        assertEquals("PLAYER", HeadIdentifier.headType("minecraft:player_head"));
        assertEquals("PLAYER", HeadIdentifier.headType("minecraft:player_wall_head"));
        assertEquals("SKELETON", HeadIdentifier.headType("minecraft:skeleton_skull"));
        assertEquals("SKELETON", HeadIdentifier.headType("minecraft:skeleton_wall_skull"));
        assertEquals("WITHER_SKELETON", HeadIdentifier.headType("minecraft:wither_skeleton_skull"));
        assertEquals("WITHER_SKELETON", HeadIdentifier.headType("minecraft:wither_skeleton_wall_skull"));
        assertEquals("ZOMBIE", HeadIdentifier.headType("minecraft:zombie_head"));
        assertEquals("CREEPER", HeadIdentifier.headType("minecraft:creeper_wall_head"));
        assertEquals("PIGLIN", HeadIdentifier.headType("minecraft:piglin_head"));
        assertEquals("DRAGON", HeadIdentifier.headType("minecraft:dragon_head"));
        assertEquals("CUSTOM", HeadIdentifier.headType("hypixel:present_head"));
        assertEquals("CUSTOM", HeadIdentifier.headType("somemod:festive_skull"));
        assertEquals("UNKNOWN", HeadIdentifier.headType("minecraft:stone"));
        assertEquals("UNKNOWN", HeadIdentifier.headType(""));
        assertEquals("UNKNOWN", HeadIdentifier.headType(null));
    }

    @Test
    @DisplayName("Unique ids are deterministic per map and position, and distinct everywhere else")
    void deterministicUniqueIds() {
        String first = HeadIdentifier.uniqueId("server:hypixel.net|Housing|minecraft:overworld", 10, 64, -20);
        String again = HeadIdentifier.uniqueId("server:hypixel.net|Housing|minecraft:overworld", 10, 64, -20);

        assertEquals(first, again);
        assertEquals(UUID.fromString(first).toString(), first);

        assertNotEquals(first, HeadIdentifier.uniqueId("server:hypixel.net|Housing|minecraft:overworld", 11, 64, -20));
        assertNotEquals(first, HeadIdentifier.uniqueId("server:hypixel.net|Housing|minecraft:overworld", 10, 65, -20));
        assertNotEquals(first, HeadIdentifier.uniqueId("server:hypixel.net|Housing|minecraft:overworld", 10, 64, -21));
        assertNotEquals(first, HeadIdentifier.uniqueId("server:hypixel.net|BedWars|minecraft:overworld", 10, 64, -20));
        assertNotEquals(first, HeadIdentifier.uniqueId("singleplayer:world|minecraft:overworld", 10, 64, -20));
    }

    @Test
    @DisplayName("Position keys combine map id and coordinates")
    void positionKeys() {
        assertEquals("mapA@1,2,3", HeadIdentifier.positionKey("mapA", 1, 2, 3));
        assertNotEquals(HeadIdentifier.positionKey("mapA", 1, 2, 3), HeadIdentifier.positionKey("mapB", 1, 2, 3));
    }

    @Test
    @DisplayName("Default Mojang skin URLs yield the hash as texture id")
    void defaultTextureUrl() {
        String encoded = base64("{\"timestamp\":1700000000000,\"profileId\":\"abc\",\"profileName\":\"PresentHunter\","
                + "\"textures\":{\"SKIN\":{\"url\":\"" + SKIN_URL + "\"}}}");

        assertEquals("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                HeadIdentifier.extractTextureIdFromBase64(encoded));
        assertEquals("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                HeadIdentifier.extractTextureId(profileWithTexture(encoded)));
    }

    @Test
    @DisplayName("Custom Hypixel event textures (non-Mojang URLs) are identified by their own path")
    void customTextureUrl() {
        String encoded = base64("{\"textures\":{\"SKIN\":{\"url\":\"https://cdn.hypixel.example/event/presents/2026/gift-head_red.png\"}}}");

        assertEquals("gift-head_red.png", HeadIdentifier.extractTextureId(profileWithTexture(encoded)));
    }

    @Test
    @DisplayName("Texture extraction tolerates malformed, missing or unrelated data")
    void malformedTextureData() {
        assertNull(HeadIdentifier.extractTextureId(null));
        assertNull(HeadIdentifier.extractTextureId(new GameProfile(UUID.randomUUID(), "NoSkin")));
        assertNull(HeadIdentifier.extractTextureIdFromBase64(null));
        assertNull(HeadIdentifier.extractTextureIdFromBase64("   "));
        assertNull(HeadIdentifier.extractTextureIdFromBase64("not-base64!!!"));
        assertNull(HeadIdentifier.extractTextureIdFromBase64(base64("this is not json")));
        assertNull(HeadIdentifier.extractTextureIdFromBase64(base64("{\"textures\":{}}")));
        assertNull(HeadIdentifier.extractTextureIdFromBase64(base64("{\"textures\":{\"CAPE\":{\"url\":\"http://textures.minecraft.net/texture/cape\"}}}")));
        assertNull(HeadIdentifier.extractTextureIdFromBase64(base64("{\"textures\":{\"SKIN\":{}}}")));
        assertNull(HeadIdentifier.extractTextureIdFromBase64(base64("{\"textures\":{\"SKIN\":{\"url\":\"\"}}}")));

        HashMultimap<String, Property> signedRaw = HashMultimap.create();
        signedRaw.put("textures", new Property("textures",
                base64("{\"textures\":{\"SKIN\":{\"url\":\"" + SKIN_URL + "\"}}}"), "sig"));
        GameProfile signatureOnly = new GameProfile(UUID.randomUUID(), "Signed", new PropertyMap(signedRaw));
        assertNotNull(HeadIdentifier.extractTextureId(signatureOnly));
    }

    @Test
    @DisplayName("Texture ids are normalized from URLs with queries, fragments and trailing slashes")
    void textureUrlNormalization() {
        assertEquals("abc123", HeadIdentifier.textureIdFromUrl("http://textures.minecraft.net/texture/abc123?dl=1#top"));
        assertEquals("abc123", HeadIdentifier.textureIdFromUrl("  http://textures.minecraft.net/texture/abc123///  "));
        assertEquals("custom.png", HeadIdentifier.textureIdFromUrl("https://example.org/a/b/custom.png"));
        assertEquals("relative-skin", HeadIdentifier.textureIdFromUrl("relative-skin"));
        assertNull(HeadIdentifier.textureIdFromUrl(null));
        assertNull(HeadIdentifier.textureIdFromUrl("   "));
        assertNull(HeadIdentifier.textureIdFromUrl("http://textures.minecraft.net/texture/"));
        assertNull(HeadIdentifier.textureIdFromUrl("https://example.org/" + "x".repeat(300)));
        assertEquals("abc123", HeadIdentifier.textureIdFromUrl("http://textures.minecraft.net/texture/abc123/extra/"));
    }
}
