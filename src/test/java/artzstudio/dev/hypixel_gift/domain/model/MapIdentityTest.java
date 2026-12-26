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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class MapIdentityTest {
    @Test
    void singleplayerIdentityUsesWorldFolderAndDimension() {
        assertEquals("singleplayer:My World|minecraft:overworld", MapIdentity.singleplayer("My World", "minecraft:overworld"));
        assertNotEquals(MapIdentity.singleplayer("My World", "minecraft:overworld"),
                MapIdentity.singleplayer("My World", "minecraft:the_nether"));
        assertNotEquals(MapIdentity.singleplayer("My World", "minecraft:overworld"),
                MapIdentity.singleplayer("Other World", "minecraft:overworld"));
        assertEquals("singleplayer:world|unknown", MapIdentity.singleplayer("  ", null));
    }

    @Test
    void multiplayerIdentityUsesServerSidebarAndDimension() {
        String housing = MapIdentity.multiplayer("hypixel.net", "§6§lHousing §7(§a1§7)", "minecraft:overworld");
        assertEquals("server:hypixel.net|Housing (1)|minecraft:overworld", housing);

        assertNotEquals(housing, MapIdentity.multiplayer("hypixel.net", "Bed Wars", "minecraft:overworld"));
        assertNotEquals(housing, MapIdentity.multiplayer("other.net", "Housing (1)", "minecraft:overworld"));
        assertNotEquals(housing, MapIdentity.multiplayer("hypixel.net", "Housing (1)", "minecraft:the_end"));
    }

    @Test
    void sidebarTitlesAreNormalized() {
        assertEquals("default", MapIdentity.normalizeSidebarTitle(null));
        assertEquals("default", MapIdentity.normalizeSidebarTitle("   "));
        assertEquals("default", MapIdentity.normalizeSidebarTitle("§a§l§r"));
        assertEquals("Bed Wars 4v4v4v4", MapIdentity.normalizeSidebarTitle("§e§lBed   Wars\n§7 4v4v4v4 "));
        assertEquals("Hypixel", MapIdentity.normalizeSidebarTitle("§cH§6y§ep§ai§bx§9e§dl"));

        String longTitle = MapIdentity.normalizeSidebarTitle("x".repeat(200));
        assertEquals(MapIdentity.MAX_TITLE_LENGTH, longTitle.length());
    }

    @Test
    void descriptionsAreShortReadableLabels() {
        assertEquals("Housing (1) \u00B7 minecraft:overworld", MapIdentity.describe("server:hypixel.net|Housing (1)|minecraft:overworld"));
        assertEquals("My World \u00B7 minecraft:overworld", MapIdentity.describe("singleplayer:My World|minecraft:overworld"));
        assertEquals("raw-map-id", MapIdentity.describe("raw-map-id"));
        assertEquals("-", MapIdentity.describe(null));
        assertEquals("-", MapIdentity.describe("  "));
    }

    @Test
    void invalidCharactersInServerIdsAreSanitizedSoTheKeyStaysSplittable() {
        assertEquals("server:a_b_c|default|minecraft:overworld", MapIdentity.multiplayer("a|b@c", null, "minecraft:overworld"));
        assertEquals("server:unknown|default|unknown", MapIdentity.multiplayer("", "", ""));
        assertEquals("title with spaces", MapIdentity.normalizeSidebarTitle("  title  with   spaces "));
    }
}
