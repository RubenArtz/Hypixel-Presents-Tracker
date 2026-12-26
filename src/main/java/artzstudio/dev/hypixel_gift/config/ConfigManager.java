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

package artzstudio.dev.hypixel_gift.config;

import artzstudio.dev.hypixel_gift.io.AtomicFileWriter;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Loads and saves {@code settings.json} atomically. Corrupt or missing files
 * fall back to defaults and are rewritten.
 */
public final class ConfigManager {
    private final Path file;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private TrackerSettings settings = new TrackerSettings();

    public ConfigManager(Path file) {
        this.file = Objects.requireNonNull(file, "file");
    }

    public TrackerSettings settings() {
        return settings;
    }

    public Path file() {
        return file;
    }

    /**
     * Loads the settings file. Returns a warning message when defaults had to be
     * used or the file could not be written, or {@code null} when everything was
     * fine.
     */
    public String load() {
        settings = new TrackerSettings();

        if (!Files.exists(file)) {
            save();
            return null;
        }

        try {
            String json = Files.readString(file, StandardCharsets.UTF_8);
            JsonElement root = JsonParser.parseString(json);
            if (root == null || !root.isJsonObject()) {
                return fallback("settings.json does not contain a JSON object");
            }

            TrackerSettings parsed = gson.fromJson(root, TrackerSettings.class);
            if (parsed == null) {
                return fallback("settings.json is empty");
            }

            parsed.sanitize();
            settings = parsed;
            return null;
        } catch (IOException | RuntimeException exception) {
            return fallback("invalid settings.json: " + exception.getMessage());
        }
    }

    private String fallback(String warning) {
        settings = new TrackerSettings();
        save();
        return warning + "; defaults were used";
    }

    public boolean save() {
        try {
            settings.sanitize();
            String json = gson.toJson(settings);
            AtomicFileWriter.atomicWrite(file, json.getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException | RuntimeException exception) {
            return false;
        }
    }
}
