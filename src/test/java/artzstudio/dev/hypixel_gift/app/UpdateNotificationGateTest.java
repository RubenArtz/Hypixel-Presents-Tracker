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

package artzstudio.dev.hypixel_gift.app;

import artzstudio.dev.hypixel_gift.support.MutableClock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpdateNotificationGateTest {
    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    @DisplayName("Update notification waits ten seconds after entering a server")
    void waitsAfterJoiningServer() {
        MutableClock clock = new MutableClock(START);
        UpdateNotificationGate gate = new UpdateNotificationGate(clock, UpdateNotificationGate.DEFAULT_DELAY);

        gate.onUpdateAvailable("1.2.0");
        assertTrue(gate.poll().isEmpty(), "must not notify outside a server");

        gate.onServerJoined();
        clock.advance(Duration.ofSeconds(9));
        assertTrue(gate.poll().isEmpty(), "must wait for the full delay");

        clock.advance(Duration.ofSeconds(1));
        assertEquals(Optional.of("1.2.0"), gate.poll());
        assertTrue(gate.poll().isEmpty(), "must notify only once");
    }

    @Test
    @DisplayName("Leaving before the delay cancels it and the next server restarts it")
    void restartsDelayAfterRejoining() {
        MutableClock clock = new MutableClock(START);
        UpdateNotificationGate gate = new UpdateNotificationGate(clock, UpdateNotificationGate.DEFAULT_DELAY);

        gate.onUpdateAvailable("1.2.0");
        gate.onServerJoined();
        clock.advance(Duration.ofSeconds(5));
        gate.onServerLeft();
        assertTrue(gate.poll().isEmpty(), "must not notify after leaving");

        gate.onServerJoined();
        assertTrue(gate.poll().isEmpty(), "next join must wait again");

        clock.advance(Duration.ofSeconds(9));
        assertTrue(gate.poll().isEmpty());

        clock.advance(Duration.ofSeconds(1));
        assertEquals(Optional.of("1.2.0"), gate.poll());
    }

    @Test
    @DisplayName("An update found while already in a server still waits for the join delay")
    void updateFoundWhileInServerWaits() {
        MutableClock clock = new MutableClock(START);
        UpdateNotificationGate gate = new UpdateNotificationGate(clock, UpdateNotificationGate.DEFAULT_DELAY);

        gate.onServerJoined();
        clock.advance(Duration.ofSeconds(2));
        gate.onUpdateAvailable("1.2.0");
        assertTrue(gate.poll().isEmpty());

        clock.advance(Duration.ofSeconds(8));
        assertEquals(Optional.of("1.2.0"), gate.poll());
    }

    @Test
    @DisplayName("An update found after the delay is delivered on the next poll")
    void updateFoundAfterDelayIsDelivered() {
        MutableClock clock = new MutableClock(START);
        UpdateNotificationGate gate = new UpdateNotificationGate(clock, UpdateNotificationGate.DEFAULT_DELAY);

        gate.onServerJoined();
        clock.advance(Duration.ofSeconds(11));
        assertTrue(gate.poll().isEmpty());
        gate.onUpdateAvailable("1.2.0");
        assertEquals(Optional.of("1.2.0"), gate.poll());
    }
}
