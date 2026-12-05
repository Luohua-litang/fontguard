package dev.fontguard.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Reads font files out of a resource pack, either a zip/jar archive or a directory.
 *
 * <p>This class is deliberately independent of Minecraft and of the mod loader so that the very
 * same code runs inside the game and inside the standalone offline CLI. A pack can only be
 * trusted by hashing exactly what it ships, therefore both sides must agree on the enumeration
 * order (sorted, case sensitive) and on the hash algorithm.
 */
public final class FontScanner {

    private FontScanner() {
    }

    public static List<FontAsset> scan(Path pack) throws IOException {
        if (Files.isDirectory(pack)) {
            return scanDirectory(pack);
        }
        return scanArchive(pack);
    }

    public static List<FontAsset> scanArchive(Path archive) throws IOException {
        List<FontAsset> assets = new ArrayList<>();
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) {
                    continue;
                }
                String name = normalise(entry.getName());
                if (!isCandidate(name)) {
                    continue;
                }
                try (InputStream in = zip.getInputStream(entry)) {
                    byte[] bytes = in.readAllBytes();
                    assets.add(new FontAsset(name, sha256(bytes), bytes.length));
                } catch (IOException broken) {
                    throw new IOException("failed to read " + name + " from " + archive, broken);
                }
            }
        }
        return sort(assets);
    }

    public static List<FontAsset> scanDirectory(Path root) throws IOException {
        List<FontAsset> assets = new ArrayList<>();
        try (var stream = Files.walk(root)) {
            for (Path file : stream.filter(Files::isRegularFile).toList()) {
                String name = normalise(root.relativize(file).toString().replace('\\', '/'));
                if (!isCandidate(name)) {
                    continue;
                }
                assets.add(new FontAsset(name, sha256(file), Files.size(file)));
            }
        }
        return sort(assets);
    }

    /** Scans a directory tree of already-loaded packs and hashes every font file. */
    public static List<FontAsset> sort(List<FontAsset> assets) {
        assets.sort(Comparator.comparing(FontAsset::path));
        return assets;
    }

    static boolean isCandidate(String path) {
        if (path == null || path.isBlank()) {
            return false;
        }
        // macOS metadata directories are not part of the pack contents.
        if (path.startsWith("__MACOSX/") || path.contains("/__MACOSX/")) {
            return false;
        }
        if (path.endsWith(".DS_Store") || path.endsWith("Thumbs.db")) {
            return false;
        }
        return FontFormat.isFontPath(path);
    }

    static String normalise(String path) {
        String cleaned = path.replace('\\', '/');
        while (cleaned.startsWith("/")) {
            cleaned = cleaned.substring(1);
        }
        return cleaned;
    }

    public static String sha256(Path path) throws IOException {
        try (InputStream in = Files.newInputStream(path)) {
            return sha256(in);
        }
    }

    public static String sha256(byte[] data) {
        MessageDigest digest = digest();
        digest.update(data);
        return HexFormat.of().formatHex(digest.digest());
    }

    public static String sha256(InputStream in) throws IOException {
        MessageDigest digest = digest();
        byte[] buffer = new byte[64 * 1024];
        int read;
        while ((read = in.read(buffer)) >= 0) {
            if (read > 0) {
                digest.update(buffer, 0, read);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is required by the Java platform", impossible);
        }
    }

    /** Human readable one line summary, used by the CLI and by log messages. */
    public static String describe(List<FontAsset> assets) {
        if (assets.isEmpty()) {
            return "no fonts";
        }
        StringBuilder sb = new StringBuilder();
        sb.append(assets.size()).append(" font file(s): ");
        for (int i = 0; i < Math.min(assets.size(), 3); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(assets.get(i).path());
        }
        if (assets.size() > 3) {
            sb.append(" (+").append(assets.size() - 3).append(" more)");
        }
        return sb.toString();
    }

    public static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
