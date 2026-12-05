package dev.fontguard.neoforge;

import com.mojang.logging.LogUtils;

import dev.fontguard.mc.FontGuardClient;

import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;

import org.slf4j.Logger;

@Mod("fontguard")
public final class FontGuardNeoForge {

    private static final Logger LOGGER = LogUtils.getLogger();

    public FontGuardNeoForge() {
        if (isClient()) {
            FontGuardClient.bootstrap(FMLPaths.GAMEDIR.get());
            LOGGER.info("[FontGuard] client guard ready");
        } else {
            LOGGER.info("[FontGuard] dedicated server: no client fonts are rendered here, guard is a no-op");
        }
    }

    /**
     * NeoForge 21.9 replaced the public {@code dist} field with {@code getDist()}. Reflection keeps
     * one source file compiling against both APIs.
     */
    private static boolean isClient() {
        try {
            Object dist = FMLEnvironment.class.getMethod("getDist").invoke(null);
            return "CLIENT".equals(String.valueOf(dist));
        } catch (ReflectiveOperationException ignored) {
            try {
                Object dist = FMLEnvironment.class.getField("dist").get(null);
                return "CLIENT".equals(String.valueOf(dist));
            } catch (ReflectiveOperationException e) {
                return false;
            }
        }
    }
}
