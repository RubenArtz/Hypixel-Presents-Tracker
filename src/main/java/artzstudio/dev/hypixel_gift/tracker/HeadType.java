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
 * Kind of skull/head block a record belongs to. Identification is based on the
 * block registry id, not only on the generic "is a skull" property, so player
 * heads, mob skulls and custom/modded heads can be told apart.
 */
public enum HeadType {
    PLAYER,
    SKELETON,
    WITHER_SKELETON,
    ZOMBIE,
    CREEPER,
    PIGLIN,
    DRAGON,
    /**
     * A skull block provided by another mod or a custom block id.
     */
    CUSTOM,
    UNKNOWN;

    /**
     * Maps a block registry id (for example {@code "minecraft:player_head"} or
     * {@code "minecraft:player_wall_head"}) to a head type.
     */
    public static HeadType fromBlockId(String blockId) {
        if (blockId == null || blockId.isBlank()) {
            return UNKNOWN;
        }

        String path = blockId.trim();
        int colon = path.indexOf(':');
        if (colon >= 0) {
            path = path.substring(colon + 1);
        }

        return switch (path) {
            case "player_head", "player_wall_head" -> PLAYER;
            case "skeleton_skull", "skeleton_wall_skull" -> SKELETON;
            case "wither_skeleton_skull", "wither_skeleton_wall_skull" -> WITHER_SKELETON;
            case "zombie_head", "zombie_wall_head" -> ZOMBIE;
            case "creeper_head", "creeper_wall_head" -> CREEPER;
            case "piglin_head", "piglin_wall_head" -> PIGLIN;
            case "dragon_head", "dragon_wall_head" -> DRAGON;
            default -> path.endsWith("_head") || path.endsWith("_skull") ? CUSTOM : UNKNOWN;
        };
    }
}