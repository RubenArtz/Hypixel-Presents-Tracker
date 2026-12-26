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

package artzstudio.dev.hypixel_gift.support;

import artzstudio.dev.hypixel_gift.domain.identity.HeadIdentifier;
import artzstudio.dev.hypixel_gift.domain.model.DetectedHead;
import artzstudio.dev.hypixel_gift.domain.model.HeadData;
import artzstudio.dev.hypixel_gift.domain.model.HeadGeometry;
import artzstudio.dev.hypixel_gift.domain.model.HeadState;
import artzstudio.dev.hypixel_gift.domain.tracking.HeadRegistry;

import java.time.Instant;

/**
 * Shared builders for tracker tests.
 */
public final class TestHeads {
    public static final String MAP_A = "server:hypixel.net|Housing A|minecraft:overworld";
    public static final String MAP_B = "server:hypixel.net|Bed Wars|minecraft:overworld";

    private TestHeads() {
    }

    public static DetectedHead detected(String mapId, int x, int y, int z) {
        return detected(mapId, x, y, z, "PLAYER", "skin-default", "PresentHunter", "11111111-2222-3333-4444-555555555555");
    }

    public static DetectedHead detected(String mapId, int x, int y, int z, String headType, String textureId,
                                        String profileName, String profileId) {
        return new DetectedHead(mapId, x, y, z, headType, textureId, profileName, profileId,
                HeadGeometry.fallbackBox(x, y, z));
    }

    /**
     * Seeds a legacy LOCALIZED (hidden pending) record, as loaded from old
     * presents.json files. Detection no longer creates these records.
     */
    public static boolean registerPending(HeadRegistry registry, DetectedHead head, Instant discoveredAt) {
        return registry.loadRecord(new HeadData(
                HeadIdentifier.uniqueId(head.mapId(), head.x(), head.y(), head.z()),
                head.mapId(), head.x(), head.y(), head.z(), head.headType(), head.textureId(),
                head.profileName(), head.profileId(), head.boxOrFallback(), HeadState.LOCALIZED,
                discoveredAt.toString(), null));
    }
}
