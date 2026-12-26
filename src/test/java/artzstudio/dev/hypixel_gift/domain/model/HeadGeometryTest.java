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

import static org.junit.jupiter.api.Assertions.*;

class HeadGeometryTest {
    @Test
    void fallbackBoxMatchesStandingHeadDimensions() {
        assertArrayEquals(new double[]{10.25, 64.0, -19.75, 10.75, 64.5, -19.25}, HeadGeometry.fallbackBox(10, 64, -20));
        assertTrue(HeadGeometry.isValidBox(HeadGeometry.fallbackBox(10, 64, -20)));
    }

    @Test
    void validBoxesAreClonedAndInvalidBoxesReplaced() {
        double[] box = {1, 2, 3, 2, 3, 4};
        double[] normalized = HeadGeometry.normalizeBox(box, 0, 0, 0);
        assertArrayEquals(box, normalized);
        normalized[0] = 99;
        assertEquals(1, box[0], "normalizeBox must return a defensive copy");

        assertArrayEquals(HeadGeometry.fallbackBox(5, 6, 7), HeadGeometry.normalizeBox(null, 5, 6, 7));
        assertArrayEquals(HeadGeometry.fallbackBox(5, 6, 7), HeadGeometry.normalizeBox(new double[]{1, 2}, 5, 6, 7));
        assertArrayEquals(HeadGeometry.fallbackBox(5, 6, 7), HeadGeometry.normalizeBox(new double[]{2, 2, 2, 1, 3, 3}, 5, 6, 7));
        assertArrayEquals(HeadGeometry.fallbackBox(5, 6, 7), HeadGeometry.normalizeBox(new double[]{Double.NaN, 0, 0, 1, 1, 1}, 5, 6, 7));
        assertFalse(HeadGeometry.isValidBox(new double[]{0, 0, 0, 0, 1, 1}));
        assertFalse(HeadGeometry.isValidBox(new double[]{0, 0, 0, 1, Double.POSITIVE_INFINITY, 1}));
    }

    @Test
    void localBoundsAreConvertedToWorldCoordinatesAndRounded() {
        double[] box = HeadGeometry.fromLocalBounds(10, 64, -20,
                0.25123456789, 0.0, 0.249999999, 0.753456789, 0.5, 0.750000001);

        assertEquals(10.251235, box[0], 1e-12);
        assertEquals(64.0, box[1], 1e-12);
        assertEquals(-19.75, box[2], 1e-12);
        assertEquals(10.753457, box[3], 1e-12);
        assertEquals(64.5, box[4], 1e-12);
        assertEquals(-19.25, box[5], 1e-12);
    }

    @Test
    void degenerateLocalBoundsFallBackToDefaultBox() {
        assertArrayEquals(HeadGeometry.fallbackBox(1, 2, 3), HeadGeometry.fromLocalBounds(1, 2, 3, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5));
    }
}
