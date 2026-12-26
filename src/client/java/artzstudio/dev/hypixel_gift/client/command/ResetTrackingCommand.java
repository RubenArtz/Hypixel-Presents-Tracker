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

package artzstudio.dev.hypixel_gift.client.command;

import artzstudio.dev.hypixel_gift.app.TrackerService;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;

/**
 * Client command that resets the whole tracking database, for example when
 * starting with a new Minecraft account:
 *
 * <pre>
 * /hypixelgift reset          shows a warning and asks for confirmation
 * /hypixelgift reset confirm  archives presents.json and clears every record
 * </pre>
 *
 * <p>The archive is written to {@code backups/presents-before-reset-<UTC>.json}
 * before anything is cleared, so the data can always be recovered.</p>
 */
public final class ResetTrackingCommand {
    private ResetTrackingCommand() {
    }

    public static void register(TrackerService trackerService) {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) ->
                dispatcher.register(ClientCommands.literal("hypixelgift")
                        .then(ClientCommands.literal("reset")
                                .executes(ResetTrackingCommand::requestConfirmation)
                                .then(ClientCommands.literal("confirm")
                                        .executes(context -> confirm(context, trackerService))))));
    }

    private static int requestConfirmation(CommandContext<FabricClientCommandSource> context) {
        context.getSource().sendFeedback(Component.translatable("command.hypixelgift.reset.warning"));
        return 1;
    }

    private static int confirm(CommandContext<FabricClientCommandSource> context, TrackerService trackerService) {
        if (trackerService == null) {
            context.getSource().sendError(Component.translatable("command.hypixelgift.reset.unavailable"));
            return 0;
        }

        TrackerService.ResetResult result = trackerService.resetAllTracking();
        if (result.error() != null) {
            context.getSource().sendError(
                    Component.translatable("command.hypixelgift.reset.archive_failed", result.error()));
            return 0;
        }
        if (result.removed() == 0) {
            context.getSource().sendFeedback(Component.translatable("command.hypixelgift.reset.none"));
            return 1;
        }

        Path archive = result.archive();
        context.getSource().sendFeedback(Component.translatable("command.hypixelgift.reset.done",
                result.removed(), archive == null ? "-" : archive.toString()));
        if (!result.saved()) {
            context.getSource().sendError(Component.translatable("command.hypixelgift.reset.save_failed"));
        }
        return 1;
    }
}
