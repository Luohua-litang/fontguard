package dev.fontguard.mc;

import dev.fontguard.core.PackInfo;
import dev.fontguard.core.Texts;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/**
 * Pause style prompt shown once per untrusted resource pack.
 *
 * <p>"Deny" is the default action (Esc and the close button both deny), so a mis-click can never
 * enable untrusted fonts. Allowing triggers an immediate resource reload so the player sees the
 * pack's actual font, and the trust decision is persisted by the core.
 */
public final class TrustPromptScreen extends Screen {

    private static final int PANEL_MAX_WIDTH = 440;
    private static final int PANEL_HEIGHT = 248;
    private static final int COLOR_TITLE = 0xFFFFFF;
    private static final int COLOR_TEXT = 0xD0D0D0;
    private static final int COLOR_WARN = 0xFFB060;
    private static final int COLOR_DIM = 0x909090;

    private final PackInfo info;
    private final Texts texts;

    public TrustPromptScreen(PackInfo info) {
        super(Component.literal("FontGuard"));
        this.info = info;
        this.texts = FontGuardClient.texts();
    }

    @Override
    protected void init() {
        int panelWidth = Math.min(PANEL_MAX_WIDTH, this.width - 40);
        int left = (this.width - panelWidth) / 2;
        int top = (this.height - PANEL_HEIGHT) / 2;
        int bottom = top + PANEL_HEIGHT - 30;
        int buttonWidth = (panelWidth - 24) / 3;

        this.addRenderableWidget(Button.builder(
                        Component.literal(texts.get(Texts.Key.BUTTON_DENY)),
                        button -> deny())
                .bounds(left + 6, bottom, buttonWidth, 20)
                .tooltip(Tooltip.create(Component.literal(texts.get(Texts.Key.TOOLTIP_DENY))))
                .build());

        this.addRenderableWidget(Button.builder(
                        Component.literal(texts.get(Texts.Key.BUTTON_SESSION)),
                        button -> allow(false))
                .bounds(left + 6 + buttonWidth + 6, bottom, buttonWidth, 20)
                .tooltip(Tooltip.create(Component.literal(texts.get(Texts.Key.TOOLTIP_SESSION))))
                .build());

        this.addRenderableWidget(Button.builder(
                        Component.literal(texts.get(Texts.Key.BUTTON_TRUST)),
                        button -> allow(true))
                .bounds(left + 6 + (buttonWidth + 6) * 2, bottom, buttonWidth, 20)
                .tooltip(Tooltip.create(Component.literal(texts.get(Texts.Key.TOOLTIP_TRUST))))
                .build());
    }

    private void deny() {
        FontGuardClient.onDenied(info);
        FontGuardClient.addChat(texts, Texts.Key.CHAT_DENIED, displayName());
        FontGuardClient.closeAndContinue(this.minecraft, false);
    }

    private void allow(boolean permanent) {
        // Persist the friendly pack name instead of the raw internal pack id.
        PackInfo subject = info.withLabel(displayName());
        FontGuardClient.onAllowed(subject, permanent);
        FontGuardClient.addChat(texts, permanent ? Texts.Key.CHAT_TRUSTED : Texts.Key.CHAT_SESSION, subject.label());
        FontGuardClient.closeAndContinue(this.minecraft, true);
    }

    private String displayName() {
        String name = PackNames.displayName(info.packId());
        return name == null || name.isBlank() ? info.packId() : name;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);

        int panelWidth = Math.min(PANEL_MAX_WIDTH, this.width - 40);
        int left = (this.width - panelWidth) / 2;
        int top = (this.height - PANEL_HEIGHT) / 2;
        graphics.fill(left, top, left + panelWidth, top + PANEL_HEIGHT, 0xE0101010);
        graphics.fill(left, top, left + panelWidth, top + 1, 0xFF3A3A3A);
        graphics.fill(left, top + PANEL_HEIGHT - 1, left + panelWidth, top + PANEL_HEIGHT, 0xFF3A3A3A);

        int y = top + 12;
        graphics.drawCenteredString(this.font, Component.literal(texts.get(Texts.Key.SCREEN_TITLE)),
                this.width / 2, y, COLOR_TITLE);
        y += 18;

        String subtitle = texts.get(Texts.Key.SCREEN_SUBTITLE, displayName(), info.fontCount());
        List<FormattedCharSequence> lines = this.font.split(Component.literal(subtitle), panelWidth - 24);
        for (FormattedCharSequence line : lines) {
            graphics.drawString(this.font, line, left + 12, y, COLOR_WARN, false);
            y += 10;
        }

        y += 4;
        graphics.drawString(this.font, Component.literal(texts.get(Texts.Key.SCREEN_PACK, displayName())),
                left + 12, y, COLOR_TEXT, false);
        y += 11;
        graphics.drawString(this.font, Component.literal(PackNames.sourceText(texts, info.source())),
                left + 12, y, COLOR_TEXT, false);
        y += 11;
        graphics.drawString(this.font, Component.literal(texts.get(Texts.Key.SCREEN_FILES, info.fileSummary())),
                left + 12, y, COLOR_DIM, false);
        y += 11;
        graphics.drawString(this.font, Component.literal(texts.get(Texts.Key.SCREEN_FINGERPRINT, info.shortFingerprint())),
                left + 12, y, COLOR_DIM, false);

        String hint = texts.get(Texts.Key.SCREEN_HINT);
        graphics.drawString(this.font, Component.literal(hint), left + 12, top + PANEL_HEIGHT - 46, COLOR_DIM, false);
    }

    @Override
    public void onClose() {
        // Esc / close button means deny, never allow.
        deny();
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
