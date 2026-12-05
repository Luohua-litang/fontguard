package dev.fontguard.harness;

import com.mojang.blaze3d.font.GlyphProvider;

import dev.fontguard.core.Config;
import dev.fontguard.core.Decision;
import dev.fontguard.core.FontGuardCore;
import dev.fontguard.core.FontGuardLog;
import dev.fontguard.core.PackInfo;
import dev.fontguard.core.TrustStore;
import dev.fontguard.mc.FontGuardClient;
import dev.fontguard.mc.PackFontScan;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.MultiPackResourceManager;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Offline integration harness: runs the real guard code against a real Minecraft
 * {@link ResourceManager} built from a real directory resource pack.
 *
 * <p>It cannot start a game, but it exercises the exact API calls the mod makes in game
 * ({@code listResourceStacks}, {@code sourcePackId}, {@code getResource}), which is where most of
 * the integration risk lives. Compiled and run with plain javac/java against the Minecraft
 * compile classpath exported by the {@code harnessClasspath} Gradle task.
 */
public final class GuardHarness {

    private static int passed;
    private static int failed;

    public static void main(String[] args) throws Exception {
        Path temp = Files.createTempDirectory("fontguard-harness");
        Path gameDir = temp.resolve("game");
        Files.createDirectories(gameDir.resolve("config"));

        Path packRoot = temp.resolve("demo-pack");
        Files.createDirectories(packRoot.resolve("assets/demo/font"));
        Files.createDirectories(packRoot.resolve("assets/demo/textures"));
        Files.write(packRoot.resolve("pack.mcmeta"),
                "{\"pack\":{\"pack_format\":34,\"description\":\"demo\"}}".getBytes(StandardCharsets.UTF_8));
        Files.write(packRoot.resolve("assets/demo/font/custom.ttf"), new byte[]{(byte) 0, (byte) 1, (byte) 2, (byte) 3});
        Files.write(packRoot.resolve("assets/demo/font/other.otf"), new byte[]{4, 5, 6});
        Files.write(packRoot.resolve("assets/demo/textures/note.txt"), "not a font".getBytes(StandardCharsets.UTF_8));

        PackLocationInfo locationInfo = new PackLocationInfo(
                "file/demo", Component.literal("Demo Pack"), PackSource.DEFAULT, Optional.empty());
        PackResources resources = new PathPackResources(locationInfo, packRoot);
        ResourceManager resourceManager = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(resources));

        FontGuardLog log = FontGuardLog.silent();
        Config config = Config.load(gameDir.resolve("config/fontguard.json"), log);
        TrustStore trust = TrustStore.load(gameDir.resolve("config/fontguard-trust.json"), log);
        FontGuardCore core = new FontGuardCore(config, trust, log);

        // 1. the real ResourceManager must expose the font under the font/ prefix
        Optional<Resource> direct = resourceManager.getResource(
                ResourceLocation.fromNamespaceAndPath("demo", "font/custom.ttf"));
        check("resource manager finds custom.ttf", direct.isPresent());
        check("resource reports the pack id", direct.map(Resource::sourcePackId).orElse("").equals("file/demo"));

        // 2. pack scan groups fonts by pack and ignores non fonts
        Map<String, PackInfo> scan = PackFontScan.scan(resourceManager, core, log);
        check("scan finds exactly one pack", scan.size() == 1);
        PackInfo info = scan.get("file/demo");
        check("scan sees the pack", info != null);
        check("scan counts ttf + otf", info != null && info.fontCount() == 2);
        check("scan produces a fingerprint", info != null && info.fingerprint() != null
                && info.fingerprint().length() == 64);
        check("scan keeps the real asset path", info != null
                && info.files().contains("assets/demo/font/custom.ttf"));
        check("scan does not duplicate the font/ segment", info != null
                && info.files().stream().noneMatch(p -> p.contains("/font/font/")));
        check("scan ignores textures", info != null && info.files().stream().noneMatch(p -> p.endsWith(".txt")));
        check("scan classifies local file pack", info != null && "file".equals(info.source()));

        // 3. the guard blocks, and can be trusted permanently
        FontGuardCore guard = new FontGuardCore(config, trust, log);
        check("untrusted pack is blocked", info != null && guard.decide(info) == Decision.BLOCK);

        // 4. the in-game gate returns an empty provider and never touches the font bytes
        FontGuardClient.bootstrap(gameDir);
        GlyphProvider blocked = FontGuardClient.gate(resourceManager,
                ResourceLocation.fromNamespaceAndPath("demo", "custom.ttf"));
        check("gate returns an empty provider", blocked != null);
        check("empty provider advertises no glyphs", blocked != null && blocked.getSupportedGlyphs().isEmpty());

        // 5. after trusting, the gate steps aside (null means "load normally")
        FontGuardClient.core().allowForever(info);
        GlyphProvider allowed = FontGuardClient.gate(resourceManager,
                ResourceLocation.fromNamespaceAndPath("demo", "custom.ttf"));
        check("trusted pack passes through", allowed == null);

        // 6. non font locations pass through untouched
        GlyphProvider notAFont = FontGuardClient.gate(resourceManager,
                ResourceLocation.fromNamespaceAndPath("demo", "textures/note.txt"));
        check("non font passes through", notAFont == null);

        System.out.println();
        System.out.println("GuardHarness: " + passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void check(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("  PASS  " + name);
        } else {
            failed++;
            System.out.println("  FAIL  " + name);
        }
    }

    private GuardHarness() {
    }
}
