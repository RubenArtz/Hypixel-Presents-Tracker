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

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/**
 * Holds a detected update version until a fixed delay has elapsed since the
 * player entered a server, then releases it once so the client can show it in
 * chat.
 */
public final class UpdateNotificationGate {
    public static final Duration DEFAULT_DELAY = Duration.ofSeconds(10);

    private final Clock clock;
    private final long delayMillis;

    private String version;
    private long enteredServerAtMillis;
    private boolean inServer;
    private boolean delivered;

    public UpdateNotificationGate() {
        this(Clock.systemUTC(), DEFAULT_DELAY);
    }

    UpdateNotificationGate(Clock clock, Duration delay) {
        this.clock = Objects.requireNonNull(clock, "clock");
        Objects.requireNonNull(delay, "delay");
        if (delay.isNegative()) {
            throw new IllegalArgumentException("delay must not be negative");
        }
        this.delayMillis = delay.toMillis();
    }

    /**
     * Records a newer version found by the background update check. The first
     * recorded version is kept until it is delivered.
     */
    public synchronized void onUpdateAvailable(String version) {
        if (delivered || version == null) {
            return;
        }
        this.version = version;
    }

    /**
     * Starts (or restarts) the delay when the player enters a server or world.
     */
    public synchronized void onServerJoined() {
        inServer = true;
        enteredServerAtMillis = clock.millis();
    }

    /**
     * Cancels the pending timing when the player leaves the server or world.
     * The next join starts the delay again.
     */
    public synchronized void onServerLeft() {
        inServer = false;
    }

    /**
     * Returns the pending update version once the delay since joining has
     * elapsed, or empty while waiting, outside a server, or after delivery.
     */
    public synchronized Optional<String> poll() {
        if (delivered || !inServer || version == null) {
            return Optional.empty();
        }
        if (clock.millis() - enteredServerAtMillis < delayMillis) {
            return Optional.empty();
        }
        delivered = true;
        String pending = version;
        version = null;
        return Optional.of(pending);
    }
}
