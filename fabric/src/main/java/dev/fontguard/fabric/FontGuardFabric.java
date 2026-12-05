package dev.fontguard.fabric;

import com.mojang.logging.LogUtils;

import dev.fontguard.mc.FontGuardClient;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;

import org.slf4j.Logger;

/** Fabric client entry point. The tick hook lives in the shared mixins. */
public final class FontGuardFabric implements ClientModInitializer {

    private static final Logger LOGGER = LogUtils.getLogger();

    @Override
    public void onInitializeClient() {
        FontGuardClient.bootstrap(FabricLoader.getInstance().getGameDir());
        LOGGER.info("[FontGuard] client guard ready");
    }
}
