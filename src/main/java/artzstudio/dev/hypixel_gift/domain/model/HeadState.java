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

/**
 * Lifecycle of a tracked head.
 *
 * <p>State codes: 0 = DISCARDED (unmarked: no box, hidden from the HUD; the
 * record is kept so the automatic detection does not bring the head back),
 * 1 = LOCALIZED (legacy pending: kept in the file for old records but no
 * longer drawn, counted or numbered) and 2 = FOUND (blue box, real gift).</p>
 */
public enum HeadState {
    LOCALIZED(1, 0xFFFFFFFF),
    FOUND(2, 0xFF2E86FF),
    DISCARDED(0, 0xFF8A8A8A);

    public static final int CODE_UNMARKED = 0;

    private final int code;
    private final int color;

    HeadState(int code, int color) {
        this.code = code;
        this.color = color;
    }

    public static HeadState fromCode(int code) {
        for (HeadState state : values()) {
            if (state.code == code) {
                return state;
            }
        }
        return null;
    }

    /**
     * Numeric code from the specification (0 = unmarked/discarded, 1 = localized, 2 = found).
     */
    public int code() {
        return code;
    }

    /**
     * ARGB stroke color used for the 3D box: white for legacy pending, blue for found.
     */
    public int color() {
        return color;
    }

    /**
     * Whether this state draws a 3D box and counts in the HUD statistics. Only
     * {@link #FOUND} is visible: legacy {@link #LOCALIZED} records stay stored
     * but are no longer shown.
     */
    public boolean isVisible() {
        return this == FOUND;
    }
}
