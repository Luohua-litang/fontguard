package dev.fontguard.mc;

import dev.fontguard.core.Texts;

import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;

/**
 * Turns Minecraft pack ids into something a player can recognise, and classifies where a pack came
 * from. Must only be called from the client thread because it touches the pack repository.
 */
public final class PackNames {

    private PackNames() {
    }

    public static String displayName(String packId) {
        if (packId == null || packId.isBlank()) {
            return "?";
        }
        try {
            PackRepository repository = Minecraft.getInstance().getResourcePackRepository();
            if (repository != null) {
                for (Pack pack : repository.getAvailablePacks()) {
                    if (packId.equals(pack.getId())) {
                        String title = pack.getTitle().getString();
                        return title == null || title.isBlank() ? packId : title;
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // The repository is not ready yet (for example very early during startup).
        }
        return packId;
    }

    public static String sourceKind(String packId) {
        if (packId == null) {
            return "file";
        }
        String id = packId.toLowerCase(java.util.Locale.ROOT);
        if (id.equals("vanilla") || id.equals("minecraft") || id.startsWith("vanilla")) {
            return "vanilla";
        }
        if (id.startsWith("server/") || id.contains("server")) {
            return "server";
        }
        if (id.startsWith("file/") || id.startsWith("/") || id.endsWith(".zip")) {
            return "file";
        }
        return "mod";
    }

    public static String sourceText(Texts texts, String kind) {
        return switch (kind) {
            case "server" -> texts.get(Texts.Key.SCREEN_SOURCE_SERVER);
            case "vanilla" -> texts.get(Texts.Key.SCREEN_SOURCE_VANILLA);
            case "mod" -> texts.get(Texts.Key.SCREEN_SOURCE_MOD);
            default -> texts.get(Texts.Key.SCREEN_SOURCE_FILE);
        };
    }
}
