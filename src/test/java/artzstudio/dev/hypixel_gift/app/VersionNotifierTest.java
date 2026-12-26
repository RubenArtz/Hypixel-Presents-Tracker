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

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class VersionNotifierTest {
    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, status == 200 ? bytes.length : -1);
        try (OutputStream output = exchange.getResponseBody()) {
            if (status == 200) {
                output.write(bytes);
            }
        }
    }

    @Test
    @DisplayName("Version comparison handles prefixes, missing components and numeric ordering")
    void comparesVersions() {
        assertTrue(VersionNotifier.isNewer("1.0.1", "1.0.0"));
        assertTrue(VersionNotifier.isNewer("v2.0.0", "1.9.9"));
        assertTrue(VersionNotifier.isNewer("1.10.0", "1.9.9"));
        assertTrue(VersionNotifier.isNewer("1.0.1", "1.0"));
        assertFalse(VersionNotifier.isNewer("1.0.0", "1.0.0"));
        assertFalse(VersionNotifier.isNewer("1.0", "1.0.0"));
        assertFalse(VersionNotifier.isNewer("0.9.9", "1.0.0"));
        assertFalse(VersionNotifier.isNewer("not-a-version", "1.0.0"));
    }

    @Test
    @DisplayName("Version text is normalized and invalid content is rejected")
    void normalizesVersionText() {
        assertEquals(Optional.of("1.2.3"), VersionNotifier.normalizeVersion("  v1.2.3 \n"));
        assertEquals(Optional.of("1.2.3"), VersionNotifier.normalizeVersion("\uFEFF1.2.3"));
        assertTrue(VersionNotifier.normalizeVersion("").isEmpty());
        assertTrue(VersionNotifier.normalizeVersion("1.2.3-beta").isEmpty());
        assertTrue(VersionNotifier.normalizeVersion("version 1.2.3").isEmpty());
        assertTrue(VersionNotifier.normalizeVersion(null).isEmpty());
    }

    @Test
    @DisplayName("Bundled version.txt is readable and matches the project version file")
    void readsBundledVersion() throws IOException {
        Optional<String> bundled = VersionNotifier.readLocalVersion();

        assertTrue(bundled.isPresent());
        String projectVersion = Files.readString(Path.of("version.txt"), StandardCharsets.UTF_8);
        assertEquals(VersionNotifier.normalizeVersion(projectVersion).orElseThrow(), bundled.get());
    }

    @Test
    @DisplayName("Update check reports only newer versions from the remote version file")
    void checksRemoteVersion() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            switch (exchange.getRequestURI().getPath()) {
                case "/newer/version.txt" -> respond(exchange, 200, "1.2.0\n");
                case "/same/version.txt" -> respond(exchange, 200, "1.0.0\n");
                case "/invalid/version.txt" -> respond(exchange, 200, "not a version\n");
                default -> respond(exchange, 404, "");
            }
        });
        server.start();
        try {
            HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
            URI base = URI.create("http://127.0.0.1:" + server.getAddress().getPort());

            VersionNotifier newer = new VersionNotifier("1.0.0", base.resolve("/newer/version.txt"), client);
            assertEquals(Optional.of("1.2.0"), newer.checkForUpdates().get(5, TimeUnit.SECONDS));

            VersionNotifier same = new VersionNotifier("1.0.0", base.resolve("/same/version.txt"), client);
            assertTrue(same.checkForUpdates().get(5, TimeUnit.SECONDS).isEmpty());

            VersionNotifier invalid = new VersionNotifier("1.0.0", base.resolve("/invalid/version.txt"), client);
            assertTrue(invalid.checkForUpdates().get(5, TimeUnit.SECONDS).isEmpty());

            VersionNotifier missing = new VersionNotifier("1.0.0", base.resolve("/missing/version.txt"), client);
            assertTrue(missing.checkForUpdates().get(5, TimeUnit.SECONDS).isEmpty());
        } finally {
            server.stop(0);
        }
    }
}
