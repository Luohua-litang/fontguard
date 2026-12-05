package dev.fontguard.mc;

import dev.fontguard.core.Config;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.util.Optional;

/**
 * Version compat for Minecraft up to 1.21.10, where resource ids are called
 * {@code net.minecraft.resources.ResourceLocation}.
 *
 * <p>1.21.11 renamed the type to {@code Identifier}; the identifier variant of this class lives in
 * {@code mcshared/compat/id-identifier} and is selected per Minecraft version by the build.
 */
public final class McCompat {

    private McCompat() {
    }

    public static String namespace(Object id) {
        return ((ResourceLocation) id).getNamespace();
    }

    public static String path(Object id) {
        return ((ResourceLocation) id).getPath();
    }

    public static boolean isBlockedFormat(Object id, Config config) {
        return config.isBlockedFormat(path(id));
    }

    public static Optional<Resource> fontResource(ResourceManager resourceManager, Object fontLocation) {
        return resourceManager.getResource(((ResourceLocation) fontLocation).withPrefix("font/"));
    }
}
