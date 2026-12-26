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
 * Pure geometry helpers for the 3D box drawn around a head.
 *
 * <p>A box is stored as a six element array
 * {@code [minX, minY, minZ, maxX, maxY, maxZ]} in world coordinates so that
 * rendering never depends on the head block still being loaded.</p>
 */
public final class HeadGeometry {
    public static final int BOX_FIELDS = 6;

    /**
     * Local bounds of a standing vanilla skull (8x8x8 pixels).
     */
    public static final double DEFAULT_MIN_X = 0.25;
    public static final double DEFAULT_MIN_Y = 0.0;
    public static final double DEFAULT_MIN_Z = 0.25;
    public static final double DEFAULT_MAX_X = 0.75;
    public static final double DEFAULT_MAX_Y = 0.5;
    public static final double DEFAULT_MAX_Z = 0.75;

    /**
     * Small inflation used when measuring a live block shape so the stroke does not z-fight.
     */
    public static final double SHAPE_INFLATION = 0.002;

    private HeadGeometry() {
    }

    /**
     * Default box for a standing head at the given block coordinates.
     */
    public static double[] fallbackBox(int x, int y, int z) {
        return new double[]{
                x + DEFAULT_MIN_X, y + DEFAULT_MIN_Y, z + DEFAULT_MIN_Z,
                x + DEFAULT_MAX_X, y + DEFAULT_MAX_Y, z + DEFAULT_MAX_Z
        };
    }

    public static boolean isValidBox(double[] box) {
        if (box == null || box.length != BOX_FIELDS) {
            return false;
        }

        for (double value : box) {
            if (!Double.isFinite(value)) {
                return false;
            }
        }

        return box[3] > box[0] && box[4] > box[1] && box[5] > box[2];
    }

    /**
     * Returns a valid copy of {@code box}, or the fallback standing-head box for
     * the given coordinates when the stored box is missing or invalid.
     */
    public static double[] normalizeBox(double[] box, int x, int y, int z) {
        if (!isValidBox(box)) {
            return fallbackBox(x, y, z);
        }

        return box.clone();
    }

    /**
     * Builds a world-space box from local block bounds (0..1) and rounds it to
     * six decimals to keep the JSON file clean and deterministic.
     */
    public static double[] fromLocalBounds(int x, int y, int z,
                                           double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        double[] box = new double[]{
                round(x + minX), round(y + minY), round(z + minZ),
                round(x + maxX), round(y + maxY), round(z + maxZ)
        };

        return isValidBox(box) ? box : fallbackBox(x, y, z);
    }

    public static double round(double value) {
        return Math.round(value * 1_000_000.0) / 1_000_000.0;
    }
}
