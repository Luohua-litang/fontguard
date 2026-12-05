package dev.fontguard.mc.mixin;

import dev.fontguard.mc.FontGuardClient;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Drives the deferred prompt UI and acts as a liveness check for the guard itself: if this mixin is
 * ever applied but the font mixin is not, the log says so instead of silently pretending to be safe.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftTickMixin {

    @Inject(method = "tick", at = @At("TAIL"))
    private void fontguard$tick(CallbackInfo ci) {
        FontGuardClient.tick();
    }
}
