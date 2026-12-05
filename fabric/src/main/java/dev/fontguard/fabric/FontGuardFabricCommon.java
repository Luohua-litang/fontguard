package dev.fontguard.fabric;

import com.mojang.logging.LogUtils;

import net.fabricmc.api.ModInitializer;

import org.slf4j.Logger;

/**
 * Fabric main entry point. Fonts are rendered on the client, so on a dedicated server the mod only
 * logs a note and stays out of the way.
 */
public final class FontGuardFabricCommon implements ModInitializer {

    private static final Logger LOGGER = LogUtils.getLogger();

    @Override
    public void onInitialize() {
        LOGGER.info("[FontGuard] loaded; on a dedicated server the guard is a no-op (no fonts are rendered)");
    }
}
