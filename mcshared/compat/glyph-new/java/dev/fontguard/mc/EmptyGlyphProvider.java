package dev.fontguard.mc;

import com.mojang.blaze3d.font.UnbakedGlyph;
import com.mojang.blaze3d.font.GlyphProvider;

import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;

/**
 * Replacement glyph provider handed to Minecraft instead of the FreeType backed one when a pack's
 * fonts are not trusted.
 *
 * <p>Variation for Minecraft 1.21.9+, where {@code GlyphInfo} was renamed to {@code UnbakedGlyph}
 * during the rendering rewrite. It advertises no glyphs, so no font bytes ever reach FreeType.
 */
public final class EmptyGlyphProvider implements GlyphProvider {

    public static final EmptyGlyphProvider INSTANCE = new EmptyGlyphProvider();

    private EmptyGlyphProvider() {
    }

    @Override
    public IntSet getSupportedGlyphs() {
        return IntSets.emptySet();
    }

    @Override
    public UnbakedGlyph getGlyph(int codepoint) {
        return null;
    }
}
