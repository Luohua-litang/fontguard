package dev.fontguard.mc;

import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.GlyphProvider;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;

/**
 * Replacement glyph provider handed to Minecraft instead of the FreeType backed one when a pack's
 * fonts are not trusted.
 *
 * <p>It advertises no glyphs, so Minecraft simply falls back to the next provider in the font
 * stack (vanilla bitmap font / unifont). No font bytes ever reach FreeType, which is exactly the
 * point: the vulnerable code path is never entered.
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
    public GlyphInfo getGlyph(int codepoint) {
        return null;
    }
}
