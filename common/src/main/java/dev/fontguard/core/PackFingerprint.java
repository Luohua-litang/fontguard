package dev.fontguard.core;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/**
 * A stable fingerprint for "all fonts shipped by one resource pack".
 *
 * <p>We intentionally do not hash the pack archive itself: different loaders wrap the same pack
 * in different containers, and the game cannot always reach the original file. Hashing the font
 * files is precise (only that content can attack FreeType) and identical for the in-game guard
 * and the offline CLI.
 *
 * <p>Format: {@code sha256( for each asset sorted by path: path + '\0' + sha256 + '\0' + size + '\n' )}
 */
public final class PackFingerprint {

    private PackFingerprint() {
    }

    public static String of(List<FontAsset> assets) {
        if (assets == null || assets.isEmpty()) {
            return null;
        }
        List<FontAsset> sorted = FontScanner.sort(new java.util.ArrayList<>(assets));
        MessageDigest digest = sha256();
        StringBuilder canonical = new StringBuilder(sorted.size() * 128);
        for (FontAsset asset : sorted) {
            canonical.append(asset.path()).append('\0')
                    .append(asset.sha256()).append('\0')
                    .append(asset.size()).append('\n');
        }
        digest.update(canonical.toString().getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest.digest());
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
