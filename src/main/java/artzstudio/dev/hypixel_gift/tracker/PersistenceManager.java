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

package artzstudio.dev.hypixel_gift.tracker;

import com.google.gson.*;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Stream;

/**
 * File persistence for tracked heads.
 *
 * <pre>
 * config/presents-tracker/
 *   presents.json                 main registry (atomic writes)
 *   presents.json.tmp             transient write buffer, only left behind on a crash
 *   settings.json                 user settings (see ConfigManager)
 *   gift-textures.json            known gift skin signatures (see GiftSignatures)
 *   import.json                   file merged by "Import JSON" in the admin screen
 *   backups/presents-*.json       periodic backups, rotated to maxBackups
 *   backups/corrupt-presents-*.json  unreadable files moved aside for inspection
 *   exports/presents-export-*.json   files produced by "Export JSON"
 * </pre>
 *
 * <p>Main file format (version 1):</p>
 * <pre>
 * {
 *   "version": 1,
 *   "savedAt": "2026-12-21T10:15:30.123Z",
 *   "records": [ { "id": "...", "mapId": "...", "x": 0, ... } ]
 * }
 * </pre>
 *
 * <p>All writes go to a temporary file in the same directory which is flushed
 * to disk ({@code force(true)}) and then atomically renamed over the target, so
 * an interruption can never leave a half-written {@code presents.json}.</p>
 */
public final class PersistenceManager {
    public static final int CURRENT_VERSION = 1;
    public static final String MAIN_FILE_NAME = "presents.json";
    public static final String TMP_FILE_NAME = MAIN_FILE_NAME + ".tmp";
    public static final String IMPORT_FILE_NAME = "import.json";
    public static final String BACKUPS_DIR_NAME = "backups";
    public static final String EXPORTS_DIR_NAME = "exports";
    public static final String BACKUP_PREFIX = "presents-";
    public static final String CORRUPT_PREFIX = "corrupt-presents-";
    public static final String EXPORT_PREFIX = "presents-export-";
    public static final String FILE_SUFFIX = ".json";

    private static final DateTimeFormatter FILE_TIMESTAMP = DateTimeFormatter
            .ofPattern("yyyyMMdd-HHmmss-SSS")
            .withZone(ZoneOffset.UTC);

    private final Path baseDir;
    private final Clock clock;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private long lastBackupMillis;

    public PersistenceManager(Path baseDir, Clock clock) {
        this.baseDir = Objects.requireNonNull(baseDir, "baseDir").toAbsolutePath().normalize();
        this.clock = Objects.requireNonNull(clock, "clock");
        this.lastBackupMillis = newestBackupMillis();
    }

    public PersistenceManager(Path baseDir) {
        this(baseDir, Clock.systemUTC());
    }

    private static Long parseBackupTimestamp(Path backup) {
        String name = backup.getFileName().toString();
        if (!name.startsWith(BACKUP_PREFIX) || !name.endsWith(FILE_SUFFIX)) {
            return null;
        }

        String stamp = name.substring(BACKUP_PREFIX.length(), name.length() - FILE_SUFFIX.length());
        int extra = stamp.indexOf('-', 16);
        if (extra >= 0) {
            stamp = stamp.substring(0, extra);
        }

        try {
            return FILE_TIMESTAMP.parse(stamp, Instant::from).toEpochMilli();
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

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

        if (version < 1 || version > CURRENT_VERSION) {
            throw new PersistenceException("Unsupported file version: " + version);
        }
    }

    /**
     * Writes {@code bytes} to a temp file next to {@code target}, forces it to
     * disk and atomically moves it over the target (falling back to a regular
     * replace when the file system does not support atomic moves). Readers of
     * {@code target} either see the complete old file or the complete new one.
     */
    @SuppressWarnings("ResultOfMethodCallIgnored")
    public static void atomicWrite(Path target, byte[] bytes) throws IOException {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(bytes, "bytes");

        Path absolute = target.toAbsolutePath();
        Path parent = absolute.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        Path temp = absolute.resolveSibling(absolute.getFileName().toString() + ".tmp");
        try {
            try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                ByteBuffer buffer = ByteBuffer.wrap(bytes);
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }

            moveWithRetry(temp, absolute);
            forceDirectory(parent);
        } catch (IOException | RuntimeException exception) {
            try {
                Files.deleteIfExists(temp);
            } catch (IOException ignored) {
                // Best effort cleanup.
            }
            throw exception;
        }
    }

    /**
     * Atomically replaces {@code target} with {@code temp}. On Windows a rename
     * can transiently fail with a sharing violation while another process (an
     * editor, antivirus, backup tool) has the target open, so it is retried a
     * few times with a short backoff. The temp file stays intact until the
     * rename succeeds, so nothing is lost if every attempt fails.
     */
    private static void moveWithRetry(Path temp, Path target) throws IOException {
        IOException lastFailure = null;
        for (int attempt = 0; attempt < 8; attempt++) {
            try {
                try {
                    Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException exception) {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                }
                return;
            } catch (IOException exception) {
                lastFailure = exception;
                try {
                    Thread.sleep(10L * (attempt + 1));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }

        throw lastFailure;
    }

    private static void forceDirectory(Path dir) {
        if (dir == null) {
            return;
        }

        // On Windows directories cannot be opened as channels; this is a no-op there.
        try (FileChannel channel = FileChannel.open(dir, StandardOpenOption.READ)) {
            channel.force(true);
        } catch (IOException | RuntimeException ignored) {
            // Not supported on this platform/file system.
        }
    }

    private static String shortMessage(Throwable throwable) {
        String message = throwable.getMessage();
        if (message == null || message.isBlank()) {
            return throwable.getClass().getSimpleName();
        }
        return message;
    }

    private static String joinWarnings(List<String> warnings) {
        if (warnings.isEmpty()) {
            return null;
        }
        return String.join("; ", warnings);
    }

    public Path baseDir() {
        return baseDir;
    }

    public Path dataFile() {
        return baseDir.resolve(MAIN_FILE_NAME);
    }

    // ------------------------------------------------------------------ load

    public Path tempFile() {
        return baseDir.resolve(TMP_FILE_NAME);
    }

    public Path settingsFile() {
        return baseDir.resolve("settings.json");
    }

    public Path giftSignaturesFile() {
        return baseDir.resolve(GiftSignatures.FILE_NAME);
    }

    public Path importFile() {
        return baseDir.resolve(IMPORT_FILE_NAME);
    }

    public Path backupsDir() {
        return baseDir.resolve(BACKUPS_DIR_NAME);
    }

    // ------------------------------------------------------------------ save

    public Path exportsDir() {
        return baseDir.resolve(EXPORTS_DIR_NAME);
    }

    /**
     * Loads {@code presents.json}. Recovery order:
     *
     * <ol>
     *   <li>A leftover valid {@code presents.json.tmp}: the previous save was
     *       interrupted after flushing the temp file but before the atomic
     *       rename. It holds the newest complete state and is promoted to main.
     *       An incomplete/garbage temp file is moved aside and ignored.</li>
     *   <li>{@code presents.json}: used when valid.</li>
     *   <li>When main is unreadable it is moved to
     *       {@code backups/corrupt-presents-<timestamp>.json} and the newest valid
     *       backup is restored and written back to main.</li>
     * </ol>
     * <p>
     * Never throws: problems are reported through {@link LoadResult#warning()}.
     */
    public LoadResult load() {
        Path main = dataFile();
        Path tmp = tempFile();
        List<String> warnings = new ArrayList<>();

        // A complete temp file is an interrupted save that is newer than main.
        LoadResult fromTemp = tryRecoverFrom(tmp, warnings);
        if (fromTemp != null) {
            return fromTemp;
        }

        if (Files.exists(main)) {
            try {
                ParsedData parsed = readDataFile(main);
                if (parsed.skipped() > 0) {
                    warnings.add(parsed.skipped() + " invalid record(s) skipped in presents.json");
                }
                return new LoadResult(parsed.records(), joinWarnings(warnings), false);
            } catch (IOException | RuntimeException exception) {
                Path corrupt = moveCorruptFile(main);
                warnings.add("presents.json was corrupt (" + shortMessage(exception)
                        + (corrupt != null ? ", saved to " + corrupt.getFileName() : "") + ")");
            }

            LoadResult fromBackup = tryRecoverFromBackups(warnings);
            if (fromBackup != null) {
                return fromBackup;
            }

            warnings.add("no valid backup was found; starting with an empty registry");
            return new LoadResult(List.of(), joinWarnings(warnings), false);
        }

        return new LoadResult(List.of(), null, false);
    }

    private LoadResult tryRecoverFrom(Path temp, List<String> warnings) {
        if (!Files.exists(temp)) {
            return null;
        }

        try {
            ParsedData parsed = readDataFile(temp);
            byte[] bytes = Files.readAllBytes(temp);
            writeMainQuietly(bytes);
            Files.deleteIfExists(temp);
            warnings.add("recovered " + parsed.records().size()
                    + " record(s) from the interrupted presents.json.tmp write");
            if (parsed.skipped() > 0) {
                warnings.add(parsed.skipped() + " invalid record(s) skipped");
            }
            return new LoadResult(parsed.records(), joinWarnings(warnings), true);
        } catch (IOException | RuntimeException exception) {
            Path corrupt = moveCorruptFile(temp);
            warnings.add("presents.json.tmp was not valid"
                    + (corrupt != null ? " (saved to " + corrupt.getFileName() + ")" : ""));
            return null;
        }
    }

    private LoadResult tryRecoverFromBackups(List<String> warnings) {
        for (Path backup : listBackups()) {
            try {
                ParsedData parsed = readDataFile(backup);
                byte[] bytes = Files.readAllBytes(backup);
                writeMainQuietly(bytes);
                warnings.add("restored backup " + backup.getFileName() + " with "
                        + parsed.records().size() + " record(s)");
                if (parsed.skipped() > 0) {
                    warnings.add(parsed.skipped() + " invalid record(s) skipped");
                }
                return new LoadResult(parsed.records(), joinWarnings(warnings), true);
            } catch (IOException | RuntimeException exception) {
                // Try the next oldest backup.
            }
        }

        return null;
    }

    private void writeMainQuietly(byte[] bytes) {
        try {
            atomicWrite(dataFile(), bytes);
        } catch (IOException exception) {
            // The data is still returned to the caller; the next save retries.
        }
    }

    private Path moveCorruptFile(Path source) {
        try {
            Path dir = backupsDir();
            Files.createDirectories(dir);
            String timestamp = FILE_TIMESTAMP.format(Instant.now(clock));
            String prefix = source.getFileName().toString().equals(TMP_FILE_NAME) ? "corrupt-tmp-" : CORRUPT_PREFIX;
            Path target = dir.resolve(prefix + timestamp + FILE_SUFFIX);
            int counter = 1;
            while (Files.exists(target)) {
                target = dir.resolve(prefix + timestamp + "-" + counter++ + FILE_SUFFIX);
            }
            try {
                Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException moveFailed) {
                Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
                Files.deleteIfExists(source);
            }
            return target;
        } catch (IOException exception) {
            return null;
        }
    }

    // ------------------------------------------------------- export / import

    /**
     * Saves all records atomically. Before overwriting the main file a backup of
     * its current content is created when the configured interval has elapsed
     * since the newest backup (or when no backup exists yet). Old backups beyond
     * {@code settings.getMaxBackups()} are deleted.
     *
     * @return {@code true} when the main file was written successfully
     */
    public boolean save(Collection<HeadData> records, TrackerSettings settings) {
        Objects.requireNonNull(records, "records");
        TrackerSettings effective = settings == null ? new TrackerSettings() : settings;
        Instant now = Instant.now(clock);

        try {
            byte[] bytes = serializeData(records, now);
            maybeBackup(effective, now);
            atomicWrite(dataFile(), bytes);
            return true;
        } catch (IOException | RuntimeException exception) {
            return false;
        }
    }

    private void maybeBackup(TrackerSettings settings, Instant now) {
        Path main = dataFile();
        if (!Files.exists(main)) {
            return;
        }

        long interval = settings.backupIntervalMillis();
        boolean noneYet = listBackups().isEmpty();
        boolean due = noneYet || lastBackupMillis <= 0 || now.toEpochMilli() - lastBackupMillis >= interval;
        if (!due) {
            return;
        }

        // Never copy a corrupt main file into the rotating backups.
        try {
            readDataFile(main);
        } catch (IOException | RuntimeException exception) {
            return;
        }

        try {
            Path dir = backupsDir();
            Files.createDirectories(dir);
            String timestamp = FILE_TIMESTAMP.format(now);
            Path backup = dir.resolve(BACKUP_PREFIX + timestamp + FILE_SUFFIX);
            int counter = 1;
            while (Files.exists(backup)) {
                backup = dir.resolve(BACKUP_PREFIX + timestamp + "-" + counter++ + FILE_SUFFIX);
            }
            atomicWrite(backup, Files.readAllBytes(main));
            lastBackupMillis = now.toEpochMilli();
            rotateBackups(settings.getMaxBackups());
        } catch (IOException exception) {
            // A failed backup must not block saving the main registry.
        }
    }

    // ------------------------------------------------------------ serialization

    /**
     * Deletes the oldest {@code presents-*.json} backups beyond {@code maxBackups}.
     */
    public void rotateBackups(int maxBackups) {
        int keep = Math.max(1, maxBackups);
        List<Path> backups = listBackups();
        for (int i = keep; i < backups.size(); i++) {
            try {
                Files.deleteIfExists(backups.get(i));
            } catch (IOException exception) {
                // Best effort.
            }
        }
    }

    /**
     * Backups sorted newest first.
     */
    public List<Path> listBackups() {
        Path dir = backupsDir();
        if (!Files.isDirectory(dir)) {
            return List.of();
        }

        List<Path> result = new ArrayList<>();
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(Files::isRegularFile)
                    .filter(path -> {
                        String name = path.getFileName().toString();
                        return name.startsWith(BACKUP_PREFIX) && name.endsWith(FILE_SUFFIX);
                    })
                    .forEach(result::add);
        } catch (IOException exception) {
            return List.of();
        }

        result.sort(Comparator.comparing((Path path) -> path.getFileName().toString()).reversed());
        return result;
    }

    private long newestBackupMillis() {
        for (Path backup : listBackups()) {
            Long parsed = parseBackupTimestamp(backup);
            if (parsed != null) {
                return parsed;
            }
        }

        return 0L;
    }

    /**
     * Writes an export copy to {@code exports/presents-export-<timestamp>.json}.
     */
    public Path export(Collection<HeadData> records) throws IOException {
        Objects.requireNonNull(records, "records");
        Instant now = Instant.now(clock);
        byte[] bytes = serializeData(records, now);
        Path dir = exportsDir();
        Files.createDirectories(dir);
        String timestamp = FILE_TIMESTAMP.format(now);
        Path target = dir.resolve(EXPORT_PREFIX + timestamp + FILE_SUFFIX);
        int counter = 1;
        while (Files.exists(target)) {
            target = dir.resolve(EXPORT_PREFIX + timestamp + "-" + counter++ + FILE_SUFFIX);
        }
        atomicWrite(target, bytes);
        return target;
    }

    /**
     * Reads the records of an export/import file. Accepts the regular tracker
     * document ({@code {"version":1,"records":[...]}}) as well as a bare JSON
     * array of records. Invalid individual records are skipped.
     *
     * @throws PersistenceException when the file is missing, unreadable, not
     *                              JSON or has an unsupported shape/version
     */
    public List<HeadData> parseImport(Path file) throws IOException {
        Objects.requireNonNull(file, "file");
        String json;
        try {
            json = Files.readString(file, StandardCharsets.UTF_8);
        } catch (java.nio.file.NoSuchFileException exception) {
            throw new PersistenceException("File does not exist: " + file, exception);
        } catch (IOException exception) {
            throw new PersistenceException("Could not read " + file.getFileName() + ": " + exception.getMessage(),
                    exception);
        }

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

    /**
     * Serializes records as a versioned tracker document (pretty printed).
     */
    public String serialize(Collection<HeadData> records, Instant savedAt) {
        Objects.requireNonNull(records, "records");
        Instant stamp = savedAt == null ? Instant.now(clock) : savedAt;

        JsonObject root = new JsonObject();
        root.addProperty("version", CURRENT_VERSION);
        root.addProperty("savedAt", stamp.toString());
        JsonArray array = new JsonArray();
        for (HeadData record : records) {
            if (record != null && record.isValid()) {
                array.add(gson.toJsonTree(record));
            }
        }
        root.add("records", array);
        return gson.toJson(root);
    }

    // ------------------------------------------------------------- atomic I/O

    private byte[] serializeData(Collection<HeadData> records, Instant savedAt) {
        return serialize(records, savedAt).getBytes(StandardCharsets.UTF_8);
    }

    private ParsedData readDataFile(Path file) throws IOException {
        String json = Files.readString(file, StandardCharsets.UTF_8);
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

        return new ParsedData(records, skipped);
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

    /**
     * Result of {@link #load()}.
     */
    public record LoadResult(List<HeadData> records, String warning, boolean recoveredFromBackup) {
        public LoadResult {
            records = List.copyOf(records);
        }

        public boolean hasWarning() {
            return warning != null && !warning.isBlank();
        }
    }

    private record ParsedData(List<HeadData> records, int skipped) {
    }
}
