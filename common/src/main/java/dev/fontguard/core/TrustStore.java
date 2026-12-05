package dev.fontguard.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Persistent "this pack's fonts are allowed" list, stored as JSON next to the mod config.
 *
 * <p>The store is fail-closed: a corrupt or unreadable file yields an empty trust list, which only
 * means the player gets asked again. It never means fonts are silently allowed.
 */
public final class TrustStore {

    private final Path file;
    private final FontGuardLog log;
    private final List<TrustEntry> entries = new ArrayList<>();

    private TrustStore(Path file, FontGuardLog log) {
        this.file = file;
        this.log = log;
    }

    public static TrustStore load(Path file, FontGuardLog log) {
        TrustStore store = new TrustStore(file, log);
        if (file == null || !Files.isRegularFile(file)) {
            return store;
        }
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            Map<String, Object> root = Json.parseObject(text);
            for (Object raw : Json.asList(root.get("entries"))) {
                TrustEntry entry = TrustEntry.fromJson(raw);
                if (entry != null && store.find(entry.fingerprint()).isEmpty()) {
                    store.entries.add(entry);
                }
            }
            log.info("loaded " + store.entries.size() + " trusted font fingerprint(s) from " + file);
        } catch (IOException | Json.JsonException e) {
            log.warn("could not read trust store " + file + " (" + e.getMessage() + "), starting empty");
            store.entries.clear();
        }
        return store;
    }

    public synchronized boolean isTrusted(String fingerprint) {
        return fingerprint != null && find(fingerprint).isPresent();
    }

    public synchronized Optional<TrustEntry> find(String fingerprint) {
        if (fingerprint == null) {
            return Optional.empty();
        }
        for (TrustEntry entry : entries) {
            if (entry.fingerprint().equals(fingerprint)) {
                return Optional.of(entry);
            }
        }
        return Optional.empty();
    }

    public synchronized List<TrustEntry> entries() {
        return List.copyOf(entries);
    }

    public synchronized void trust(PackInfo pack, String source) {
        if (pack == null || pack.fingerprint() == null) {
            return;
        }
        if (find(pack.fingerprint()).isPresent()) {
            return;
        }
        entries.add(new TrustEntry(
                pack.fingerprint(),
                pack.packId(),
                pack.label(),
                source,
                Instant.now().toString()));
        save();
    }

    public synchronized boolean revoke(String fingerprint) {
        boolean removed = entries.removeIf(entry -> entry.fingerprint().equals(fingerprint));
        if (removed) {
            save();
        }
        return removed;
    }

    public synchronized void save() {
        if (file == null) {
            return;
        }
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("version", 1);
        List<Object> list = new ArrayList<>();
        for (TrustEntry entry : entries) {
            list.add(entry.toJson());
        }
        root.put("entries", list);
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, Json.write(root), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log.warn("could not save trust store " + file + ": " + e.getMessage());
        }
    }

    public Path file() {
        return file;
    }
}
