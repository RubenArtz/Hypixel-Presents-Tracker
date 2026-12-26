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

package artzstudio.dev.hypixel_gift.client.map;

import artzstudio.dev.hypixel_gift.domain.model.MapIdentity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;

import java.nio.file.Path;

/**
 * Resolves the identifier of the map the player is currently in.
 *
 * <ul>
 *   <li>Singleplayer: world folder + dimension.</li>
 *   <li>Multiplayer: server address + scoreboard sidebar title + dimension. On
 *       Hypixel the sidebar shows the current game/lobby (for example
 *       "Housing" or "Bed Wars"), which keeps records separated per game mode
 *       and per mini-game instance title while remaining stable inside a map.</li>
 * </ul>
 */
public final class MapIdentityResolver {
    private static final String FALLBACK_WORLD = "world";
    private static final String FALLBACK_IP = "unknown";

    private MapIdentityResolver() {
    }

    public static String resolve(Minecraft minecraft) {
        if (minecraft == null || minecraft.level == null) {
            return null;
        }

        String dimension = minecraft.level.dimension().identifier().toString();

        if (minecraft.hasSingleplayerServer() && minecraft.getSingleplayerServer() != null) {
            String folder = FALLBACK_WORLD;
            try {
                Path root = minecraft.getSingleplayerServer().getWorldPath(LevelResource.ROOT);
                if (root.getFileName() != null) {
                    folder = root.getFileName().toString();
                }
            } catch (RuntimeException exception) {
                // Keep the fallback folder; identity stays stable for the session.
            }
            return MapIdentity.singleplayer(folder, dimension);
        }

        ServerData server = minecraft.getCurrentServer();
        String ip = server == null || server.ip.isBlank() ? FALLBACK_IP : server.ip;
        return MapIdentity.multiplayer(ip, readSidebarTitle(minecraft), dimension);
    }

    private static String readSidebarTitle(Minecraft minecraft) {
        if (minecraft.level == null) {
            return null;
        }

        try {
            Objective objective = minecraft.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
            if (objective == null) {
                return null;
            }
            return objective.getDisplayName().getString();
        } catch (RuntimeException exception) {
            return null;
        }
    }
}
