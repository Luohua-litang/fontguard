package dev.fontguard.mc.mixin;

import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.datafixers.util.Either;

import dev.fontguard.mc.FontGuardClient;

import net.minecraft.client.gui.font.providers.GlyphProviderDefinition;
import net.minecraft.client.gui.font.providers.TrueTypeGlyphProviderDefinition;
import net.minecraft.server.packs.resources.ResourceManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The single choke point for the minecraft2shell attack surface.
 *
 * <p>Minecraft asks {@code TrueTypeGlyphProviderDefinition#unpack()} for a loader that will open the
 * font file and hand its bytes to FreeType. We wrap that loader: for an untrusted pack the wrapper
 * returns an empty {@link GlyphProvider} and the font bytes are never opened, so no TrueType
 * bytecode is ever executed. Trusted packs keep the original loader unchanged.
 *
 * <p>Because the decision is made here and not by editing pack contents, the rest of the pack
 * (models, textures, sounds, lang files) keeps working normally.
 */
@Mixin(TrueTypeGlyphProviderDefinition.class)
public abstract class TrueTypeGlyphProviderDefinitionMixin {

    @Inject(method = "unpack", at = @At("RETURN"), cancellable = true)
    private void fontguard$wrapLoader(
            CallbackInfoReturnable<Either<GlyphProviderDefinition.Loader, GlyphProviderDefinition.Reference>> cir) {
        Either<GlyphProviderDefinition.Loader, GlyphProviderDefinition.Reference> original = cir.getReturnValue();
        if (original == null) {
            return;
        }
        GlyphProviderDefinition.Loader loader = original.left().orElse(null);
        if (loader == null) {
            return;
        }
        var fontLocation = ((TrueTypeGlyphProviderDefinition) (Object) this).location();
        GlyphProviderDefinition.Loader guarded = (ResourceManager resourceManager) -> {
            GlyphProvider blocked = FontGuardClient.gate(resourceManager, fontLocation);
            if (blocked != null) {
                return blocked;
            }
            return loader.load(resourceManager);
        };
        cir.setReturnValue(Either.left(guarded));
    }
}
