package dev.fontguard.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * User facing settings, stored in {@code config/fontguard.json}.
 *
 * <p>Defaults are the safe ones: the guard is on, all FreeType backed font formats are blocked,
 * and the player is asked before any pack is trusted.
 */
public final class Config {

    private final Path file;
    private final FontGuardLog log;

    private boolean enabled = true;
    private boolean chatNotice = true;
    private boolean promptOnJoin = true;
    private EnumSet<FontFormat> blockedFormats = EnumSet.allOf(FontFormat.class);

    private Config(Path file, FontGuardLog log) {
        this.file = file;
        this.log = log;
    }

    public static Config load(Path file, FontGuardLog log) {
        Config config = new Config(file, log);
        if (file == null || !Files.isRegularFile(file)) {
            config.save();
            return config;
        }
        try {
            Map<String, Object> root = Json.parseObject(Files.readString(file, StandardCharsets.UTF_8));
            config.enabled = Json.bool(root, "enabled", true);
            config.chatNotice = Json.bool(root, "chatNotice", true);
            config.promptOnJoin = Json.bool(root, "promptOnJoin", true);
            List<String> formats = Json.stringList(root, "blockedFormats", List.of("ttf", "otf", "ttc", "otc"));
            EnumSet<FontFormat> parsed = FontFormat.parseSet(formats);
            config.blockedFormats = parsed.isEmpty() ? EnumSet.allOf(FontFormat.class) : parsed;
        } catch (IOException | Json.JsonException e) {
            log.warn("could not read config " + file + " (" + e.getMessage() + "), using defaults");
        }
        return config;
    }

    public boolean enabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        save();
    }

    public boolean chatNotice() {
        return chatNotice;
    }

    public boolean promptOnJoin() {
        return promptOnJoin;
    }

    public EnumSet<FontFormat> blockedFormats() {
        return EnumSet.copyOf(blockedFormats);
    }

    public boolean isBlockedFormat(String path) {
        return FontFormat.byPath(path).map(blockedFormats::contains).orElse(false);
    }

    public void save() {
        if (file == null) {
            return;
        }
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("version", 1);
        root.put("enabled", enabled);
        root.put("chatNotice", chatNotice);
        root.put("promptOnJoin", promptOnJoin);
        List<Object> formats = new ArrayList<>();
        for (FontFormat format : blockedFormats) {
            formats.add(format.extension());
        }
        root.put("blockedFormats", formats);
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, Json.write(root), StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.warn("could not save config " + file + ": " + e.getMessage());
        }
    }

    public Path file() {
        return file;
    }
}
