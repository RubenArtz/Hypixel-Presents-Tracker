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

package artzstudio.dev.hypixel_gift.patterns;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GiftSignaturesTest {
    private static final String GREEN_GIFT = "d08ce7deba56b726a832b61115ca163361359c30434f7d5e3c3faa6fe4052";
    private static final String RED_GIFT = "6cef9aa14e884773eac134a4ee8972063f466de678363cf7b1a21a85b7";

    @TempDir
    Path tempDir;

    private static String base64For(String textureHash) {
        String json = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + textureHash + "\"}}}";
        return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("Missing gift-textures.json is created with the default present textures")
    void defaultsAreCreated() {
        GiftSignatures signatures = new GiftSignatures(tempDir.resolve("gift-textures.json"));

        assertNull(signatures.load());
        assertTrue(Files.exists(signatures.file()));
        assertTrue(signatures.shouldSeedFromFoundRecords());
        assertEquals(2, signatures.size());
        assertTrue(signatures.matches(GREEN_GIFT));
        assertTrue(signatures.matches(RED_GIFT));
        assertFalse(signatures.matches("some-other-skin"));
        assertFalse(signatures.matches(null));
    }

    @Test
    @DisplayName("An existing empty list stays empty on reload and is not re-seeded")
    void emptyFileStaysEmpty() throws IOException {
        Path file = tempDir.resolve("gift-textures.json");
        Files.writeString(file, "{\"version\":1,\"textures\":[]}", StandardCharsets.UTF_8);
        GiftSignatures signatures = new GiftSignatures(file);

        assertNull(signatures.load());
        assertTrue(signatures.isEmpty());
        assertFalse(signatures.shouldSeedFromFoundRecords());
        assertEquals("{\"version\":1,\"textures\":[]}".replace("\n", "").replace(" ", ""),
                Files.readString(file, StandardCharsets.UTF_8).replaceAll("\\s+", ""));
    }

    @Test
    @DisplayName("Corrupt or unsupported files fall back to the defaults with a warning")
    void corruptFileFallsBackToDefaults() throws IOException {
        Path corrupt = tempDir.resolve("corrupt.json");
        Files.writeString(corrupt, "{not valid json", StandardCharsets.UTF_8);
        GiftSignatures signatures = new GiftSignatures(corrupt);

        String warning = signatures.load();
        assertNotNull(warning);
        assertTrue(signatures.shouldSeedFromFoundRecords());
        assertEquals(List.of(GREEN_GIFT, RED_GIFT), signatures.all());

        Path future = tempDir.resolve("future.json");
        Files.writeString(future, "{\"version\":99,\"textures\":[\"abc\"]}", StandardCharsets.UTF_8);
        GiftSignatures other = new GiftSignatures(future);
        assertNotNull(other.load());
        assertTrue(other.matches(GREEN_GIFT));
    }

    @Test
    @DisplayName("Hashes, texture URLs and base64 textures values normalize to the same texture id")
    void normalizationAcceptsHashUrlAndBase64() {
        String base64 = base64For(GREEN_GIFT);
        assertEquals(GREEN_GIFT, GiftSignatures.normalizeSignature(GREEN_GIFT));
        assertEquals(GREEN_GIFT, GiftSignatures.normalizeSignature(GREEN_GIFT.toUpperCase()));
        assertEquals(GREEN_GIFT, GiftSignatures.normalizeSignature("  " + GREEN_GIFT + "\n"));
        assertEquals(GREEN_GIFT,
                GiftSignatures.normalizeSignature("http://textures.minecraft.net/texture/" + GREEN_GIFT));
        assertEquals(GREEN_GIFT, GiftSignatures.normalizeSignature(base64));
        assertEquals(GREEN_GIFT, GiftSignatures.normalizeSignature(base64.substring(0, 20) + "\n  " + base64.substring(20)));

        // Custom (non-hex) texture ids keep their case.
        assertEquals("CustomSkin_01", GiftSignatures.normalizeSignature("https://example.org/texture/CustomSkin_01"));
        assertEquals("CustomSkin_01", GiftSignatures.normalizeSignature("CustomSkin_01"));

        assertNull(GiftSignatures.normalizeSignature(null));
        assertNull(GiftSignatures.normalizeSignature("   "));
        assertNull(GiftSignatures.normalizeSignature("not valid base64 !!!"));
        assertNull(GiftSignatures.normalizeSignature("two words"));
        assertNull(GiftSignatures.normalizeSignature(base64For(" ")));
        StringBuilder huge = new StringBuilder();
        for (int i = 0; i < 5000; i++) {
            huge.append('a');
        }
        assertNull(GiftSignatures.normalizeSignature(huge.toString()));
    }

    @Test
    @DisplayName("Adding a raw base64 value stores its hash, deduplicates and persists")
    void addBase64PersistsNormalizedHash() throws IOException {
        Path file = tempDir.resolve("gift-textures.json");
        GiftSignatures signatures = new GiftSignatures(file);
        assertNull(signatures.load());

        String other = "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789";
        assertTrue(signatures.add(base64For(other)));
        assertFalse(signatures.add(other), "duplicate in another form is rejected");
        assertFalse(signatures.add(other.toUpperCase()));
        assertTrue(signatures.contains(other));
        assertTrue(signatures.matches(other));
        assertFalse(signatures.add("invalid !!!"));
        assertFalse(signatures.add(null));
        assertEquals(3, signatures.size());
        assertTrue(signatures.save());

        String saved = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(saved.contains(other));
        assertFalse(saved.contains(base64For(other).substring(0, 24)), "base64 must be stored as its hash, not verbatim");

        GiftSignatures reloaded = new GiftSignatures(file);
        assertNull(reloaded.load());
        assertFalse(reloaded.shouldSeedFromFoundRecords());
        assertEquals(3, reloaded.size());
        assertTrue(reloaded.matches(other));
        assertTrue(reloaded.remove(other.toUpperCase()));
        assertFalse(reloaded.remove(other));
        assertEquals(2, reloaded.size());
        assertTrue(reloaded.save());

        GiftSignatures afterRemoval = new GiftSignatures(file);
        assertNull(afterRemoval.load());
        assertFalse(afterRemoval.matches(other));
        assertEquals(2, afterRemoval.size());
    }

    @Test
    @DisplayName("Invalid entries in a valid file are skipped with a warning and the file is canonicalized")
    void invalidEntriesAreSkipped() throws IOException {
        Path file = tempDir.resolve("gift-textures.json");
        String base64 = base64For("ABCDEF0123");
        Files.writeString(file,
                "{\"version\":1,\"textures\":[\" " + base64 + " \",\"bad value\",\"\",\"abcdef0123\",\"abcdef0123\"]}",
                StandardCharsets.UTF_8);
        GiftSignatures signatures = new GiftSignatures(file);

        String warning = signatures.load();
        assertNotNull(warning);
        assertFalse(signatures.shouldSeedFromFoundRecords());
        assertEquals(List.of("abcdef0123"), signatures.all());

        GiftSignatures reloaded = new GiftSignatures(file);
        assertNull(reloaded.load(), "canonicalized file is clean on the next load");
        assertEquals(List.of("abcdef0123"), reloaded.all());
    }
}
