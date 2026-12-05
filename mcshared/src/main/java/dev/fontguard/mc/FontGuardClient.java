package dev.fontguard.mc;

import com.mojang.blaze3d.font.GlyphProvider;

import dev.fontguard.core.Config;
import dev.fontguard.core.Decision;
import dev.fontguard.core.FontGuardCore;
import dev.fontguard.core.FontGuardLog;
import dev.fontguard.core.PackInfo;
import dev.fontguard.core.Texts;
import dev.fontguard.core.TrustStore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Client side glue: decides whether a font may be loaded, queues prompts for untrusted packs and
 * drives the prompt UI from the client tick.
 */
public final class FontGuardClient {

    /** Give the resource reload time to finish before interrupting the player with a screen. */
    private static final int PROMPT_DELAY_TICKS = 40;

    private static final Map<ResourceManager, Map<String, PackInfo>> SCAN_CACHE =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static final Queue<PackInfo> PROMPT_QUEUE = new ConcurrentLinkedQueue<>();
    private static final Set<String> QUEUED = ConcurrentHashMap.newKeySet();
    private static final Set<String> NOTIFIED = ConcurrentHashMap.newKeySet();

    private static volatile FontGuardCore core;
    private static volatile int ticksSinceBlock;
    private static volatile boolean mixinSeen;
    private static volatile int ticksAlive;
    private static volatile Boolean fontMixinApplied;

    private FontGuardClient() {
    }

    public static void bootstrap(Path gameDir) {
        if (gameDir == null) {
            return;
        }
        FontGuardLog log = FontGuardLog.file(gameDir.resolve("logs").resolve("fontguard.log"), System.out);
        Config config = Config.load(gameDir.resolve("config").resolve("fontguard.json"), log);
        TrustStore trust = TrustStore.load(gameDir.resolve("config").resolve("fontguard-trust.json"), log);
        core = new FontGuardCore(config, trust, log);
        log.info("FontGuard initialised (enabled=" + config.enabled() + ", formats=" + config.blockedFormats() + ")");
    }

    public static FontGuardCore core() {
        return core;
    }

    public static boolean ready() {
        return core != null;
    }

    /** Called by the mixin as soon as the game ticks; proves the injection point is live. */
    public static void markMixinSeen() {
        if (!mixinSeen) {
            mixinSeen = true;
            if (core != null) {
                core.setMixinActive(true);
            }
        }
    }

    public static boolean mixinSeen() {
        return mixinSeen;
    }

    /**
     * Guard entry point used by the glyph provider mixin.
     *
     * @return an empty provider when the font must not be loaded, or {@code null} to let vanilla
     *         load it normally
     */
    public static GlyphProvider gate(ResourceManager resourceManager, Object fontLocation) {
        FontGuardCore guard = core;
        if (guard == null || !guard.config().enabled() || fontLocation == null) {
            return null;
        }
        try {
            Map<String, PackInfo> scan = SCAN_CACHE.computeIfAbsent(resourceManager,
                    key -> PackFontScan.scan(key, guard, guard.log()));
            Optional<Resource> resource = McCompat.fontResource(resourceManager, fontLocation);
            if (resource.isEmpty()) {
                return null;
            }
            String packId = resource.get().sourcePackId();
            PackInfo info = scan.get(packId);
            if (info == null || info.fingerprint() == null) {
                return null;
            }
            Decision decision = guard.decide(info);
            if (decision == Decision.BLOCK) {
                requestPrompt(info, guard);
                return EmptyGlyphProvider.INSTANCE;
            }
            return null;
        } catch (RuntimeException e) {
            guard.log().error("guard failed for " + fontLocation + ", allowing vanilla load", e);
            return null;
        }
    }

    private static void requestPrompt(PackInfo info, FontGuardCore guard) {
        ticksSinceBlock = 0;
        if (!QUEUED.add(info.fingerprint())) {
            return;
        }
        PROMPT_QUEUE.add(info);
        if (NOTIFIED.add(info.fingerprint())) {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft != null) {
                Texts texts = texts();
                String message = texts.get(Texts.Key.NOTICE_BLOCKED, 1, info.fontCount());
                minecraft.execute(() -> {
                    if (minecraft.gui != null) {
                        minecraft.gui.getChat().addMessage(Component.literal("[FontGuard] " + message));
                    }
                });
            }
        }
        guard.log().info("blocked " + info.fontCount() + " font file(s) from pack " + info.packId()
                + " (" + info.shortFingerprint() + ")");
    }

    /** Called once per client tick from {@code MinecraftTickMixin}. */
    public static void tick() {
        markMixinSeen();
        if (core == null) {
            return;
        }
        verifyGuardApplied();
        if (PROMPT_QUEUE.isEmpty()) {
            ticksSinceBlock = Math.min(ticksSinceBlock + 1, PROMPT_DELAY_TICKS);
            return;
        }
        ticksSinceBlock++;
        if (ticksSinceBlock < PROMPT_DELAY_TICKS) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.getOverlay() != null) {
            return;
        }
        Screen current = minecraft.screen;
        boolean calm = current == null || current instanceof TitleScreen || current instanceof PauseScreen;
        if (!calm) {
            return;
        }
        PackInfo next = nextQueued();
        if (next != null) {
            minecraft.setScreen(new TrustPromptScreen(next));
        }
    }

    /**
     * Verifies that the font mixin really landed on the target class. Mixin injects the handler
     * method into the target, so its presence is a reliable liveness signal. If it is missing we
     * degrade loudly instead of pretending to protect the player.
     */
    private static void verifyGuardApplied() {
        if (fontMixinApplied != null) {
            return;
        }
        if (++ticksAlive < 40) {
            return;
        }
        boolean applied;
        try {
            Class<?> target = Class.forName("net.minecraft.client.gui.font.providers.TrueTypeGlyphProviderDefinition");
            applied = java.util.Arrays.stream(target.getDeclaredMethods())
                    .anyMatch(method -> method.getName().endsWith("fontguard$wrapLoader"));
        } catch (Throwable t) {
            applied = false;
        }
        fontMixinApplied = applied;
        FontGuardCore guard = core;
        if (guard == null) {
            return;
        }
        if (!applied) {
            guard.setMixinActive(false);
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft != null && guard.config().chatNotice()) {
                Texts texts = texts();
                minecraft.execute(() -> addChat(texts, Texts.Key.CHAT_MIXIN_MISSING));
            }
        } else {
            guard.log().info("font mixin verified on TrueTypeGlyphProviderDefinition");
        }
    }

    static PackInfo nextQueued() {
        PackInfo info = PROMPT_QUEUE.poll();
        if (info == null) {
            return null;
        }
        QUEUED.remove(info.fingerprint());
        if (core != null) {
            core.markPrompted(info);
        }
        ticksSinceBlock = 0;
        return info;
    }

    static boolean hasQueued() {
        return !PROMPT_QUEUE.isEmpty();
    }

    static void onAllowed(PackInfo info, boolean permanent) {
        FontGuardCore guard = core;
        if (guard == null) {
            return;
        }
        if (permanent) {
            guard.allowForever(info);
        } else {
            guard.allowForSession(info);
        }
    }

    static void onDenied(PackInfo info) {
        if (core != null) {
            core.deny(info);
        }
    }

    public static Texts texts() {
        Minecraft minecraft = Minecraft.getInstance();
        String language = "en_us";
        try {
            if (minecraft != null && minecraft.getLanguageManager() != null) {
                language = minecraft.getLanguageManager().getSelected();
            }
        } catch (RuntimeException ignored) {
            // Language manager is unavailable very early during startup.
        }
        return Texts.forLanguage(language);
    }

    /** Re-reads the trust store after the CLI or the player edited it by hand. */
    public static void reloadTrustStore(Path gameDir) {
        if (core == null || gameDir == null) {
            return;
        }
        TrustStore store = TrustStore.load(gameDir.resolve("config").resolve("fontguard-trust.json"), core.log());
        core.replaceTrustStore(store);
        FontGuardLog log = core.log();
        try {
            SCAN_CACHE.clear();
        } catch (RuntimeException e) {
            log.warn("could not clear scan cache: " + e);
        }
    }

    static void addChat(Texts texts, Texts.Key key, Object... args) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.gui == null) {
            return;
        }
        minecraft.gui.getChat().addMessage(Component.literal("[FontGuard] " + texts.get(key, args)));
    }

    static void closeAndContinue(Minecraft minecraft, boolean reload) {
        PackInfo next = nextQueued();
        if (next != null) {
            minecraft.setScreen(new TrustPromptScreen(next));
            return;
        }
        minecraft.setScreen(null);
        if (reload) {
            try {
                minecraft.reloadResourcePacks();
            } catch (RuntimeException e) {
                if (core != null) {
                    core.log().warn("could not reload resource packs: " + e);
                }
            }
        }
    }
}
