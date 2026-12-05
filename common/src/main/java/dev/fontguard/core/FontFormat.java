package dev.fontguard.core;

import java.util.Locale;
import java.util.Optional;

/**
 * Font container formats that are decoded by FreeType in Minecraft 1.20.5+.
 *
 * <p>Minecraft hands any font provider that points at one of these files to FreeType, and
 * FreeType executes the font's TrueType bytecode (hinting). The minecraft2shell vulnerability
 * lives in that bytecode interpreter, so all of these formats are treated as untrusted input.
 */
public enum FontFormat {
    TTF("ttf"),
    OTF("otf"),
    TTC("ttc"),
    OTC("otc");

    private final String extension;

    FontFormat(String extension) {
        this.extension = extension;
    }

    public String extension() {
        return extension;
    }

    public static Optional<FontFormat> byPath(String path) {
        if (path == null) {
            return Optional.empty();
        }
        int dot = path.lastIndexOf('.');
        if (dot < 0) {
            return Optional.empty();
        }
        String ext = path.substring(dot + 1).toLowerCase(Locale.ROOT);
        for (FontFormat format : values()) {
            if (format.extension.equals(ext)) {
                return Optional.of(format);
            }
        }
        return Optional.empty();
    }

    public static boolean isFontPath(String path) {
        return byPath(path).isPresent();
    }

    /** Parses a comma separated list such as {@code "ttf, otf"}. Unknown names are ignored. */
    public static java.util.EnumSet<FontFormat> parseSet(Iterable<String> names) {
        java.util.EnumSet<FontFormat> set = java.util.EnumSet.noneOf(FontFormat.class);
        if (names == null) {
            return set;
        }
        for (String name : names) {
            if (name == null) {
                continue;
            }
            String normalised = name.trim().toLowerCase(Locale.ROOT);
            for (FontFormat format : values()) {
                if (format.extension.equals(normalised)) {
                    set.add(format);
                }
            }
        }
        return set;
    }
}
