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

package artzstudio.dev.hypixel_gift.patterns;

import artzstudio.dev.hypixel_gift.domain.identity.HeadIdentifier;
import artzstudio.dev.hypixel_gift.io.AtomicFileWriter;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Known "gift head" skin signatures persisted in {@code gift-textures.json}.
 *
 * <p>Minecraft stores the skin of a player head in the {@code textures}
 * property of its game profile as a base64 string such as
 * {@code {"textures":{"SKIN":{"url":"http://textures.minecraft.net/texture/<hash>"}}}}.
 * {@link HeadIdentifier} already decodes that base64 and extracts the stable
 * texture hash (stored as {@code textureId} in every record). Comparing that
 * hash is equivalent to comparing the whole base64 value, but it is stable
 * against whitespace/JSON formatting differences, so the signature list stores
 * normalized texture ids.</p>
 *
 * <p>{@link #add(String)} and {@link #normalizeSignature(String)} also accept
 * the raw base64 value (even line-wrapped), a full texture URL or a bare
 * hash, so a base64 copied from a wiki, a profile dump or the clipboard can be
 * used directly as a gift pattern.</p>
 *
 * <p>File format:</p>
 * <pre>
 * {
 *   "version": 1,
 *   "textures": [ "&lt;textureId&gt;", ... ]
 * }
 * </pre>
 */
public final class GiftSignatures {
    public static final String FILE_NAME = "gift-textures.json";
    public static final int CURRENT_VERSION = 1;
    /**
     * Gift skins of the Hypixel Presents event: the green present with a cyan
     * ribbon and the red present with a gold ribbon. They are only written to
     * disk when {@code gift-textures.json} does not exist yet; afterwards the
     * file is the source of truth (an empty list stays empty).
     */
    public static final String TEXTURE_GREEN_PRESENT =
            "d08ce7deba56b726a832b61115ca163361359c30434f7d5e3c3faa6fe4052";
    public static final String TEXTURE_RED_PRESENT =
            "6cef9aa14e884773eac134a4ee8972063f466de678363cf7b1a21a85b7";
    public static final List<String> DEFAULT_TEXTURES = List.of(
            TEXTURE_GREEN_PRESENT,
            TEXTURE_RED_PRESENT);
    private static final int MAX_TEXTURE_ID_LENGTH = 256;
    private static final int MAX_SIGNATURE_INPUT_LENGTH = 4096;
    private final Path file;
    private final LinkedHashSet<String> signatures = new LinkedHashSet<>();
    private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    /**
     * {@code true} when the last {@link #load()} created the file with the
     * defaults or replaced a corrupt file, meaning the caller may seed it with
     * the textures of already FOUND records without resurrecting a pattern the
     * user deliberately removed from an existing file.
     */
    private boolean seedFromFoundRecords;

    public GiftSignatures(Path file) {
        this.file = Objects.requireNonNull(file, "file");
    }

    /**
     * Normalizes a record's {@code textureId}: trims it, rejects blanks,
     * whitespace and overlong values, and lowercases pure hex hashes so the
     * comparison is case-insensitive.
     */
    public static String normalizeTextureId(String textureId) {
        if (textureId == null) {
            return null;
        }

        String value = textureId.trim();
        if (value.isEmpty() || value.length() > MAX_TEXTURE_ID_LENGTH) {
            return null;
        }

        for (int i = 0; i < value.length(); i++) {
            if (Character.isWhitespace(value.charAt(i))) {
                return null;
            }
        }

        return isHex(value) ? value.toLowerCase(Locale.ROOT) : value;
    }

    // ------------------------------------------------------------ persistence

    /**
     * Normalizes any accepted gift signature form to a texture id:
     *
     * <ol>
     *   <li>a full texture URL ({@code .../texture/<hash>}) → its hash;</li>
     *   <li>a base64 {@code textures} property value (whitespace/line wraps are
     *       ignored) → the hash of its {@code SKIN.url};</li>
     *   <li>a bare texture hash/id.</li>
     * </ol>
     *
     * @return the normalized texture id, or {@code null} when the value is not
     * a valid signature
     */
    public static String normalizeSignature(String rawValue) {
        if (rawValue == null) {
            return null;
        }

        String trimmed = rawValue.trim();
        if (trimmed.isEmpty()) {
            return null;
        }

        // Base64 copied from a web page or an editor often contains line breaks.
        String compact = trimmed.replaceAll("\\s+", "");
        if (compact.isEmpty() || compact.length() > MAX_SIGNATURE_INPUT_LENGTH) {
            return null;
        }

        if (compact.startsWith("http://") || compact.startsWith("https://") || compact.contains("/texture/")) {
            return normalizeTextureId(HeadIdentifier.textureIdFromUrl(compact));
        }

        String fromBase64 = normalizeTextureId(HeadIdentifier.extractTextureIdFromBase64(compact));
        if (fromBase64 != null) {
            return fromBase64;
        }
        if (isJsonBase64(compact)) {
            // It is a textures base64 payload, just without a usable SKIN url.
            return null;
        }

        // Anything else is only valid as a bare texture id when it has no inner whitespace.
        if (!compact.equals(trimmed)) {
            return null;
        }

        return normalizeTextureId(compact);
    }

    /**
     * Whether {@code compact} is standard base64 that decodes to a JSON object.
     */
    private static boolean isJsonBase64(String compact) {
        if (compact.length() < 4 || compact.length() % 4 != 0) {
            return false;
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(compact);
            return new String(decoded, StandardCharsets.UTF_8).trim().startsWith("{");
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static boolean isHex(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
            if (!hex) {
                return false;
            }
        }
        return true;
    }

    public Path file() {
        return file;
    }

    /**
     * Loads the signatures file. A missing file is created with the default
     * gift textures; a corrupt or unsupported file falls back to the defaults
     * and is rewritten. Valid entries may be texture hashes, URLs or base64
     * values and are normalized to texture ids.
     *
     * @return a warning when invalid entries were skipped or defaults had to be
     * used, or {@code null} when everything was fine
     */
    public String load() {
        signatures.clear();
        seedFromFoundRecords = false;

        if (!Files.exists(file)) {
            signatures.addAll(DEFAULT_TEXTURES);
            seedFromFoundRecords = true;
            save();
            return null;
        }

        try {
            String json = Files.readString(file, StandardCharsets.UTF_8);
            FileData data = gson.fromJson(json, FileData.class);
            if (data == null || data.textures == null) {
                return fallback("gift-textures.json does not contain a 'textures' list");
            }
            if (data.version != 0 && data.version != CURRENT_VERSION) {
                return fallback("unsupported gift-textures.json version: " + data.version);
            }

            int invalid = 0;
            for (String raw : data.textures) {
                String normalized = normalizeSignature(raw);
                if (normalized == null) {
                    invalid++;
                } else {
                    signatures.add(normalized);
                }
            }

            // Canonicalize the file: base64/URL entries become texture ids and
            // duplicates disappear. An intentionally empty list stays empty.
            save();
            if (invalid > 0) {
                return "gift-textures.json: " + invalid + " invalid entry(ies) ignored";
            }
            return null;
        } catch (IOException | RuntimeException exception) {
            return fallback("invalid gift-textures.json: " + exception.getMessage());
        }
    }

    // ------------------------------------------------------------- queries

    /**
     * Whether the last {@link #load()} created the file or recovered it from a
     * corrupt state, so the caller may add the textures of existing FOUND
     * records as patterns. {@code false} for a valid existing file, including
     * an intentionally empty one.
     */
    public boolean shouldSeedFromFoundRecords() {
        return seedFromFoundRecords;
    }

    private String fallback(String warning) {
        signatures.clear();
        signatures.addAll(DEFAULT_TEXTURES);
        seedFromFoundRecords = true;
        save();
        return warning + "; default patterns were used";
    }

    /**
     * Writes the signatures atomically. Returns {@code true} on success.
     */
    public boolean save() {
        try {
            FileData data = new FileData();
            data.version = CURRENT_VERSION;
            data.textures = new ArrayList<>(signatures);
            String json = gson.toJson(data);
            AtomicFileWriter.atomicWrite(file, json.getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException | RuntimeException exception) {
            return false;
        }
    }

    /**
     * Whether {@code textureId} (a record's texture hash) matches a known gift signature.
     */
    public boolean matches(String textureId) {
        String normalized = normalizeTextureId(textureId);
        return normalized != null && signatures.contains(normalized);
    }

    /**
     * Whether a raw value (hash, URL or base64) is already a known signature.
     */
    public boolean contains(String rawValue) {
        String normalized = normalizeSignature(rawValue);
        return normalized != null && signatures.contains(normalized);
    }

    // ------------------------------------------------------------ mutations

    public int size() {
        return signatures.size();
    }

    public boolean isEmpty() {
        return signatures.isEmpty();
    }

    // --------------------------------------------------------- normalization

    /**
     * Known texture ids in insertion order.
     */
    public List<String> all() {
        return List.copyOf(signatures);
    }

    /**
     * Adds a gift signature from a texture id, a texture URL or a base64
     * {@code textures} value.
     *
     * @return {@code true} when the value was valid and not already present
     */
    public boolean add(String rawValue) {
        String normalized = normalizeSignature(rawValue);
        return normalized != null && signatures.add(normalized);
    }

    /**
     * Removes a signature.
     *
     * @return {@code true} when it was present
     */
    public boolean remove(String rawValue) {
        String normalized = normalizeSignature(rawValue);
        return normalized != null && signatures.remove(normalized);
    }

    /**
     * File DTO; field names are part of the file format.
     */
    private static final class FileData {
        int version = CURRENT_VERSION;
        List<String> textures = new ArrayList<>();
    }
}
