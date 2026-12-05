package dev.fontguard.core;

/**
 * One font file found inside a resource pack.
 *
 * @param path   pack relative path, for example {@code assets/example/font/custom.ttf}
 * @param sha256 lower case hex SHA-256 of the file contents
 * @param size   file size in bytes
 */
public record FontAsset(String path, String sha256, long size) {

    public FontAsset {
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("path must not be blank");
        }
        if (sha256 == null || sha256.length() != 64) {
            throw new IllegalArgumentException("sha256 must be a 64 character hex string");
        }
        if (size < 0) {
            throw new IllegalArgumentException("size must not be negative");
        }
    }

    public FontFormat format() {
        return FontFormat.byPath(path).orElseThrow();
    }
}
