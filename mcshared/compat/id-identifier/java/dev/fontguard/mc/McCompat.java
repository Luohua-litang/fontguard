package dev.fontguard.mc;

import dev.fontguard.core.Config;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.util.Optional;

/**
 * Version compat for Minecraft 1.21.11+, where {@code ResourceLocation} was renamed to
 * {@code Identifier}.
 */
public final class McCompat {

    private McCompat() {
    }

    public static String namespace(Object id) {
        return ((Identifier) id).getNamespace();
    }

    public static String path(Object id) {
        return ((Identifier) id).getPath();
    }

    public static boolean isBlockedFormat(Object id, Config config) {
        return config.isBlockedFormat(path(id));
    }

    public static Optional<Resource> fontResource(ResourceManager resourceManager, Object fontLocation) {
        return resourceManager.getResource(((Identifier) fontLocation).withPrefix("font/"));
    }
}
