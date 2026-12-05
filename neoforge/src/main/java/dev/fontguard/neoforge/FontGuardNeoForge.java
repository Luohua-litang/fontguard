package dev.fontguard.neoforge;

import com.mojang.logging.LogUtils;

import dev.fontguard.mc.FontGuardClient;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

import org.slf4j.Logger;

/**
 * NeoForge entry point.
 *
 * <p>The mod can be installed on both sides: on a dedicated server it only logs a note, because
 * fonts are rendered on the client. The actual guard lives in {@link FontGuardClient} and is loaded
 * lazily so the server never touches client classes.
 *
 * <p>The prompt UI is driven from the game event bus rather than a mixin. That way, if the mixin
 * config ever fails to load, the liveness check still runs and the player is warned instead of
 * being silently unprotected.
 */
@Mod("fontguard")
public final class FontGuardNeoForge {

    private static final Logger LOGGER = LogUtils.getLogger();

    public FontGuardNeoForge(IEventBus modEventBus) {
        if (FMLEnvironment.dist.isClient()) {
            FontGuardClient.bootstrap(FMLPaths.GAMEDIR.get());
            NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> FontGuardClient.tick());
            LOGGER.info("[FontGuard] client guard ready; mixin config fontguard.mixins.json");
        } else {
            LOGGER.info("[FontGuard] dedicated server: no client fonts are rendered here, guard is a no-op");
        }
    }
}
