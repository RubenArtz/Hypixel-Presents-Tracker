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

import artzstudio.dev.hypixel_gift.HypixelGift;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.regex.Pattern;

/**
 * Compares the version bundled in {@code version.txt} with the version file
 * published on GitHub and reports when a newer release is available.
 */
public final class VersionNotifier {
    /**
     * Version file on the {@code main} branch. Edit the root {@code version.txt}
     * and push it to GitHub to publish a new version for the runtime check.
     */
    public static final URI DEFAULT_VERSION_URI = URI.create(
            "https://raw.githubusercontent.com/RubenArtz/Hypixel-Presents-Tracker/main/version.txt");

    private static final int HTTP_OK = 200;
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);
    private static final Pattern VERSION_PATTERN = Pattern.compile("[vV]?(\\d{1,9}(?:\\.\\d{1,9})*)");

    private final String localVersion;
    private final URI versionUri;
    private final HttpClient httpClient;

    public VersionNotifier(String localVersion) {
        this(localVersion, DEFAULT_VERSION_URI, HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build());
    }

    VersionNotifier(String localVersion, URI versionUri, HttpClient httpClient) {
        this.localVersion = normalizeVersion(localVersion)
                .orElseThrow(() -> new IllegalArgumentException("Invalid local version: " + localVersion));
        this.versionUri = Objects.requireNonNull(versionUri, "versionUri");
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient");
    }

    /**
     * Reads and normalizes the version bundled in the mod JAR.
     */
    public static Optional<String> readLocalVersion() {
        try (InputStream stream = VersionNotifier.class.getResourceAsStream("/version.txt")) {
            if (stream == null) {
                HypixelGift.LOGGER.warn("Presents Tracker version.txt resource is missing");
                return Optional.empty();
            }
            String content = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            Optional<String> version = normalizeVersion(content);
            if (version.isEmpty()) {
                HypixelGift.LOGGER.warn("Presents Tracker version.txt does not contain a valid version");
            }
            return version;
        } catch (IOException | RuntimeException exception) {
            HypixelGift.LOGGER.warn("Presents Tracker could not read version.txt: {}", exception.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Strips whitespace and an optional leading {@code v}, rejecting text that
     * is not a dotted numeric version such as {@code 1.2.3}.
     */
    public static Optional<String> normalizeVersion(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String trimmed = raw.strip();
        if (trimmed.startsWith("\uFEFF")) {
            trimmed = trimmed.substring(1).strip();
        }
        if (!VERSION_PATTERN.matcher(trimmed).matches()) {
            return Optional.empty();
        }
        return Optional.of(trimmed.startsWith("v") || trimmed.startsWith("V")
                ? trimmed.substring(1)
                : trimmed);
    }

    /**
     * Returns {@code true} when {@code candidate} is strictly newer than
     * {@code current}; missing trailing components count as zero.
     */
    public static boolean isNewer(String candidate, String current) {
        Optional<List<Integer>> candidateParts = parseParts(candidate);
        Optional<List<Integer>> currentParts = parseParts(current);
        if (candidateParts.isEmpty() || currentParts.isEmpty()) {
            return false;
        }
        List<Integer> newer = candidateParts.get();
        List<Integer> older = currentParts.get();
        int length = Math.max(newer.size(), older.size());
        for (int i = 0; i < length; i++) {
            int newerPart = i < newer.size() ? newer.get(i) : 0;
            int olderPart = i < older.size() ? older.get(i) : 0;
            if (newerPart != olderPart) {
                return newerPart > olderPart;
            }
        }
        return false;
    }

    private static Optional<List<Integer>> parseParts(String raw) {
        return normalizeVersion(raw).map(version -> Arrays.stream(version.split("\\."))
                .map(Integer::parseInt)
                .toList());
    }

    /**
     * Asynchronously fetches the version file from GitHub and returns the newer
     * remote version when one is available. Network and HTTP errors are logged
     * and reported as an empty result.
     */
    public CompletableFuture<Optional<String>> checkForUpdates() {
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(versionUri)
                    .header("Accept", "text/plain")
                    .header("User-Agent", "Hypixel-Presents-Tracker/" + localVersion)
                    .timeout(REQUEST_TIMEOUT)
                    .GET()
                    .build();
        } catch (RuntimeException exception) {
            HypixelGift.LOGGER.warn("Presents Tracker could not build the update request: {}",
                    exception.getMessage());
            return CompletableFuture.completedFuture(Optional.empty());
        }

        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenApply(response -> {
                    if (response.statusCode() != HTTP_OK) {
                        HypixelGift.LOGGER.info("Presents Tracker update check returned HTTP {}",
                                response.statusCode());
                        return Optional.<String>empty();
                    }
                    Optional<String> remoteVersion = normalizeVersion(response.body());
                    if (remoteVersion.isEmpty()) {
                        HypixelGift.LOGGER.warn("Presents Tracker update check received an invalid version.txt");
                        return Optional.<String>empty();
                    }
                    String published = remoteVersion.get();
                    boolean newer = isNewer(published, localVersion);
                    HypixelGift.LOGGER.info("Presents Tracker update check: installed {}, published {} ({})",
                            localVersion, published, newer ? "update available" : "up to date");
                    return newer ? remoteVersion : Optional.<String>empty();
                })
                .exceptionally(error -> {
                    Throwable cause = error instanceof CompletionException && error.getCause() != null
                            ? error.getCause()
                            : error;
                    HypixelGift.LOGGER.info("Presents Tracker update check failed: {}", cause.toString());
                    return Optional.empty();
                });
    }
}
