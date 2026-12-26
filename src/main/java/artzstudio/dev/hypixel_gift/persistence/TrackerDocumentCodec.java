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

package artzstudio.dev.hypixel_gift.persistence;

import artzstudio.dev.hypixel_gift.domain.model.HeadData;
import com.google.gson.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Reads and writes the JSON document formats used by the tracker.
 */
final class TrackerDocumentCodec {
    private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static void checkVersion(JsonObject object) throws PersistenceException {
        JsonElement versionElement = object.get("version");
        if (versionElement == null || !versionElement.isJsonPrimitive()
                || !versionElement.getAsJsonPrimitive().isNumber()) {
            throw new PersistenceException("Missing 'version' field");
        }

        int version;
        try {
            version = versionElement.getAsInt();
        } catch (RuntimeException exception) {
            throw new PersistenceException("Invalid 'version' field", exception);
        }

        if (version < 1 || version > PersistenceManager.CURRENT_VERSION) {
            throw new PersistenceException("Unsupported file version: " + version);
        }
    }

    String serialize(Collection<HeadData> records, Instant savedAt) {
        JsonObject root = new JsonObject();
        root.addProperty("version", PersistenceManager.CURRENT_VERSION);
        root.addProperty("savedAt", savedAt.toString());
        JsonArray array = new JsonArray();
        for (HeadData record : records) {
            if (record != null && record.isValid()) {
                array.add(gson.toJsonTree(record));
            }
        }
        root.add("records", array);
        return gson.toJson(root);
    }

    ParsedDocument parseRegistry(String json) throws PersistenceException {
        JsonElement root;
        try {
            root = JsonParser.parseString(json);
        } catch (RuntimeException exception) {
            throw new PersistenceException("Invalid JSON", exception);
        }

        if (root == null || !root.isJsonObject()) {
            throw new PersistenceException("The file does not contain a JSON object");
        }

        JsonObject object = root.getAsJsonObject();
        checkVersion(object);
        JsonElement recordsElement = object.get("records");
        if (recordsElement == null || !recordsElement.isJsonArray()) {
            throw new PersistenceException("Missing 'records' list");
        }

        List<HeadData> records = new ArrayList<>();
        int skipped = 0;
        for (JsonElement element : recordsElement.getAsJsonArray()) {
            HeadData record = parseRecord(element);
            if (record != null) {
                records.add(record);
            } else {
                skipped++;
            }
        }

        return new ParsedDocument(records, skipped);
    }

    List<HeadData> parseImport(String json) throws PersistenceException {
        JsonElement root;
        try {
            root = JsonParser.parseString(json);
        } catch (RuntimeException exception) {
            throw new PersistenceException("The file does not contain valid JSON", exception);
        }

        JsonArray array;
        if (root != null && root.isJsonArray()) {
            array = root.getAsJsonArray();
        } else if (root != null && root.isJsonObject()) {
            JsonObject object = root.getAsJsonObject();
            checkVersion(object);
            JsonElement recordsElement = object.get("records");
            if (recordsElement == null || !recordsElement.isJsonArray()) {
                throw new PersistenceException("The file does not contain the 'records' list");
            }
            array = recordsElement.getAsJsonArray();
        } else {
            throw new PersistenceException("The file does not contain a valid JSON object or array");
        }

        List<HeadData> records = new ArrayList<>();
        for (JsonElement element : array) {
            HeadData record = parseRecord(element);
            if (record != null) {
                records.add(record);
            }
        }

        return records;
    }

    private HeadData parseRecord(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return null;
        }

        try {
            HeadData record = gson.fromJson(element, HeadData.class);
            if (record == null || !record.isValid()) {
                return null;
            }
            record.sanitize();
            return record;
        } catch (RuntimeException exception) {
            return null;
        }
    }

    record ParsedDocument(List<HeadData> records, int skipped) {
    }
}
