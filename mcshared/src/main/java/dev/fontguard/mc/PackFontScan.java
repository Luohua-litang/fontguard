package dev.fontguard.mc;

import dev.fontguard.core.FontAsset;
import dev.fontguard.core.FontGuardCore;
import dev.fontguard.core.FontGuardLog;
import dev.fontguard.core.FontScanner;
import dev.fontguard.core.PackFingerprint;
import dev.fontguard.core.PackInfo;

import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads every font file that the currently loaded resource packs provide and groups them by pack.
 *
 * <p>{@link ResourceManager#listResourceStacks(String, java.util.function.Predicate)} is used on
 * purpose: it returns <em>all</em> candidates for a path, including ones shadowed by a higher pack,
 * so a pack cannot hide a malicious font behind another pack that ships the same file name.
 */
public final class PackFontScan {

    private PackFontScan() {
    }

    /**
     * @return pack id to {@link PackInfo}, never null, possibly empty
     */
    public static Map<String, PackInfo> scan(ResourceManager resourceManager, FontGuardCore core, FontGuardLog log) {
        Map<String, List<FontAsset>> fontsByPack = new LinkedHashMap<>();
        Map<String, List<String>> pathsByPack = new HashMap<>();

        Map<?, List<Resource>> stacks;
        try {
            stacks = resourceManager.listResourceStacks("font",
                    location -> McCompat.isBlockedFormat(location, core.config()));
        } catch (RuntimeException e) {
            log.warn("could not enumerate font resources: " + e);
            return Map.of();
        }

        for (Map.Entry<?, List<Resource>> entry : stacks.entrySet()) {
            Object location = entry.getKey();
            // ResourceManager#listResourceStacks keeps the directory prefix in the path, so this is
            // already "font/<file>". Joining it with "font/" again would duplicate the segment and
            // make the in-game fingerprint differ from the CLI fingerprint for the same pack.
            String path = "assets/" + McCompat.namespace(location) + "/" + McCompat.path(location);
            for (Resource resource : entry.getValue()) {
                try (InputStream in = resource.open()) {
                    byte[] bytes = in.readAllBytes();
                    String packId = resource.sourcePackId();
                    fontsByPack.computeIfAbsent(packId, ignored -> new ArrayList<>())
                            .add(new FontAsset(path, FontScanner.sha256(bytes), bytes.length));
                    pathsByPack.computeIfAbsent(packId, ignored -> new ArrayList<>()).add(path);
                } catch (IOException | RuntimeException e) {
                    log.warn("could not read font " + path + ": " + e);
                }
            }
        }

        Map<String, PackInfo> result = new LinkedHashMap<>();
        for (Map.Entry<String, List<FontAsset>> entry : fontsByPack.entrySet()) {
            List<FontAsset> assets = FontScanner.sort(entry.getValue());
            List<String> paths = new ArrayList<>(pathsByPack.getOrDefault(entry.getKey(), List.of()));
            paths.sort(Comparator.naturalOrder());
            String fingerprint = PackFingerprint.of(assets);
            String source = PackNames.sourceKind(entry.getKey());
            result.put(entry.getKey(), new PackInfo(
                    entry.getKey(),
                    entry.getKey(),
                    source,
                    fingerprint,
                    assets.size(),
                    paths));
        }
        return result;
    }
}
