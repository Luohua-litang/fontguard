package dev.fontguard.cli;

import dev.fontguard.core.Config;
import dev.fontguard.core.Decision;
import dev.fontguard.core.FontAsset;
import dev.fontguard.core.FontGuardCore;
import dev.fontguard.core.FontGuardLog;
import dev.fontguard.core.FontScanner;
import dev.fontguard.core.Json;
import dev.fontguard.core.PackFingerprint;
import dev.fontguard.core.PackInfo;
import dev.fontguard.core.Texts;
import dev.fontguard.core.TrustEntry;
import dev.fontguard.core.TrustStore;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Offline verification tool for FontGuard.
 *
 * <p>It performs exactly the same font discovery, hashing and fingerprinting as the in-game guard,
 * but without Minecraft. Use it to check a suspicious pack, to inspect the trust list, or to
 * confirm that vanilla resources are not flagged.
 */
public final class Main {

    private static final String VERSION = "1.0.0";

    public static void main(String[] args) {
        if (args.length == 0 || isHelp(args[0])) {
            printHelp();
            return;
        }
        String command = args[0].toLowerCase(Locale.ROOT);
        Options options = Options.parse(args);
        int exit;
        try {
            exit = switch (command) {
                case "scan" -> scan(options);
                case "trust" -> trust(options);
                case "list" -> list(options);
                case "revoke" -> revoke(options);
                case "version", "--version", "-v" -> {
                    System.out.println("FontGuard CLI " + VERSION);
                    yield 0;
                }
                default -> {
                    System.err.println("Unknown command: " + command);
                    printHelp();
                    yield 2;
                }
            };
        } catch (IOException e) {
            System.err.println("I/O error: " + e.getMessage());
            exit = 1;
        }
        if (exit != 0) {
            System.exit(exit);
        }
    }

    private static int scan(Options options) throws IOException {
        Path pack = options.requiredPath("scan <pack.zip|pack-dir>");
        if (!Files.exists(pack)) {
            System.err.println("Path does not exist: " + pack);
            return 1;
        }
        FontGuardLog log = FontGuardLog.silent();
        TrustStore trust = TrustStore.load(options.store, log);
        Config config = Config.load(options.config, log);
        FontGuardCore core = new FontGuardCore(config, trust, log);

        List<FontAsset> assets = FontScanner.scan(pack);
        String fingerprint = PackFingerprint.of(assets);
        PackInfo info = new PackInfo(
                options.packId == null ? "file/" + pack.getFileName() : options.packId,
                options.label == null ? pack.getFileName().toString() : options.label,
                options.source,
                fingerprint,
                assets.size(),
                assets.stream().map(FontAsset::path).toList());

        Decision decision = assets.isEmpty() ? Decision.ALLOW : trust.isTrusted(fingerprint) ? Decision.ALLOW : Decision.BLOCK;
        String verdict = assets.isEmpty() ? "CLEAN (no fonts)" : decision == Decision.ALLOW ? "TRUSTED" : "UNTRUSTED";

        if (options.json) {
            Map<String, Object> root = new LinkedHashMap<>();
            root.put("tool", "fontguard-cli");
            root.put("version", VERSION);
            root.put("path", pack.toAbsolutePath().toString());
            root.put("packId", info.packId());
            root.put("label", info.label());
            root.put("source", info.source());
            root.put("fingerprint", fingerprint);
            root.put("fontCount", assets.size());
            root.put("verdict", verdict);
            List<Object> files = new ArrayList<>();
            for (FontAsset asset : assets) {
                Map<String, Object> file = new LinkedHashMap<>();
                file.put("path", asset.path());
                file.put("sha256", asset.sha256());
                file.put("size", asset.size());
                files.add(file);
            }
            root.put("fonts", files);
            System.out.println(Json.write(root));
            return 0;
        }

        System.out.println("FontGuard scan");
        System.out.println("  路径 / path      : " + pack.toAbsolutePath());
        System.out.println("  资源包 / pack    : " + info.label() + " (" + info.packId() + ", " + info.source() + ")");
        System.out.println("  字体数 / fonts   : " + assets.size());
        System.out.println("  指纹 / fingerprint: " + (fingerprint == null ? "-" : fingerprint));
        System.out.println("  结论 / verdict   : " + verdict);
        if (!assets.isEmpty()) {
            System.out.println("  文件 / files     :");
            for (FontAsset asset : assets) {
                System.out.printf("    - %-60s %s  %d bytes%n", asset.path(), asset.sha256().substring(0, 16), asset.size());
            }
            System.out.println();
            if (decision == Decision.ALLOW) {
                System.out.println("该资源包的字体已被信任，游戏内不会拦截。/ Fonts of this pack are trusted.");
            } else {
                System.out.println("游戏内会拦截这些字体并询问玩家。/ These fonts would be blocked and the player asked.");
                System.out.println("确认可信后可运行: java -jar fontguard-cli.jar trust \"" + pack + "\"");
            }
        }
        return 0;
    }

    private static int trust(Options options) throws IOException {
        Path pack = options.requiredPath("trust <pack.zip|pack-dir>");
        if (!Files.exists(pack)) {
            System.err.println("Path does not exist: " + pack);
            return 1;
        }
        FontGuardLog log = FontGuardLog.console(System.out);
        TrustStore trust = TrustStore.load(options.store, log);
        List<FontAsset> assets = FontScanner.scan(pack);
        if (assets.isEmpty()) {
            System.out.println("该资源包不含任何字体，无需信任。/ No fonts found, nothing to trust.");
            return 0;
        }
        String fingerprint = PackFingerprint.of(assets);
        PackInfo info = new PackInfo(
                options.packId == null ? "file/" + pack.getFileName() : options.packId,
                options.label == null ? pack.getFileName().toString() : options.label,
                options.source,
                fingerprint,
                assets.size(),
                assets.stream().map(FontAsset::path).toList());
        trust.trust(info, options.source);
        System.out.println("已写入信任列表 / trusted: " + fingerprint);
        System.out.println("信任库 / store: " + options.store.toAbsolutePath());
        return 0;
    }

    private static int list(Options options) {
        FontGuardLog log = FontGuardLog.silent();
        TrustStore trust = TrustStore.load(options.store, log);
        if (!Files.isRegularFile(options.store)) {
            System.out.println("信任库不存在 / trust store not found: " + options.store.toAbsolutePath());
            return 0;
        }
        List<TrustEntry> entries = trust.entries();
        if (options.json) {
            Map<String, Object> root = new LinkedHashMap<>();
            root.put("store", options.store.toAbsolutePath().toString());
            root.put("count", entries.size());
            List<Object> list = new ArrayList<>();
            for (TrustEntry entry : entries) {
                list.add(entry.toJson());
            }
            root.put("entries", list);
            System.out.println(Json.write(root));
            return 0;
        }
        System.out.println("信任库 / trust store: " + options.store.toAbsolutePath());
        System.out.println("共 %d 条 / %d entries".formatted(entries.size(), entries.size()));
        for (TrustEntry entry : entries) {
            System.out.printf("  %s  %-32s  %s%n", entry.fingerprint().substring(0, 16), entry.label(), entry.addedAt());
        }
        return 0;
    }

    private static int revoke(Options options) {
        if (options.positional.isEmpty()) {
            System.err.println("revoke <fingerprint|pack.zip>");
            return 2;
        }
        FontGuardLog log = FontGuardLog.console(System.out);
        TrustStore trust = TrustStore.load(options.store, log);
        String target = options.positional.get(0);
        if (trust.revoke(target)) {
            System.out.println("已撤销 / revoked: " + target);
            return 0;
        }
        // Allow revoking by pack path too.
        try {
            Path pack = Path.of(target);
            if (Files.exists(pack)) {
                String fingerprint = PackFingerprint.of(FontScanner.scan(pack));
                if (fingerprint != null && trust.revoke(fingerprint)) {
                    System.out.println("已撤销 / revoked: " + fingerprint);
                    return 0;
                }
            }
        } catch (IOException e) {
            System.err.println("I/O error: " + e.getMessage());
        }
        System.out.println("未找到匹配的信任记录 / no matching entry: " + target);
        return 1;
    }

    private static boolean isHelp(String arg) {
        return switch (arg.toLowerCase(Locale.ROOT)) {
            case "help", "-h", "--help", "/?" -> true;
            default -> false;
        };
    }

    private static void printHelp() {
        String help = """
                FontGuard CLI %s - offline font guard for Minecraft resource packs
                FontGuard 离线检查工具：扫描资源包里的字体并管理信任列表

                用法 / usage:
                  java -jar fontguard-cli.jar scan   <pack.zip|pack-dir> [--json] [--store <file>]
                  java -jar fontguard-cli.jar trust  <pack.zip|pack-dir> [--label <name>] [--source server|file|mod]
                  java -jar fontguard-cli.jar list   [--json] [--store <file>]
                  java -jar fontguard-cli.jar revoke <fingerprint|pack.zip> [--store <file>]

                选项 / options:
                  --json            机器可读输出 / machine readable output
                  --store <file>    信任库路径，默认 ./fontguard-trust.json
                  --config <file>   配置文件路径，默认 ./fontguard.json
                  --label <name>    显示名称 / display name
                  --source <kind>   来源: server, file, mod (默认 file)
                  --pack-id <id>    Minecraft pack id（默认 file/<文件名>）

                退出码 / exit codes:
                  0 ok, 1 I/O error, 2 bad arguments
                """.formatted(VERSION);
        System.out.print(help);
    }

    /** Extremely small flag parser; supports {@code --key value} and {@code --flag}. */
    private static final class Options {
        private boolean json;
        private Path store = Path.of("fontguard-trust.json");
        private Path config = Path.of("fontguard.json");
        private String label;
        private String source = "file";
        private String packId;
        private final List<String> positional = new ArrayList<>();

        static Options parse(String[] args) {
            Options options = new Options();
            for (int i = 1; i < args.length; i++) {
                String arg = args[i];
                switch (arg) {
                    case "--json" -> options.json = true;
                    case "--store" -> options.store = Path.of(next(args, ++i, "--store"));
                    case "--config" -> options.config = Path.of(next(args, ++i, "--config"));
                    case "--label" -> options.label = next(args, ++i, "--label");
                    case "--source" -> options.source = next(args, ++i, "--source");
                    case "--pack-id" -> options.packId = next(args, ++i, "--pack-id");
                    case "-h", "--help" -> {
                        printHelp();
                        System.exit(0);
                    }
                    default -> options.positional.add(arg);
                }
            }
            return options;
        }

        private static String next(String[] args, int index, String flag) {
            if (index >= args.length) {
                throw new IllegalArgumentException(flag + " needs a value");
            }
            return args[index];
        }

        Path requiredPath(String usage) {
            if (positional.isEmpty()) {
                throw new IllegalArgumentException("missing path, usage: " + usage);
            }
            return Path.of(positional.get(0));
        }
    }

    private Main() {
    }

    static {
        // Keep the CLI output readable on Windows consoles with a non UTF-8 code page.
        try {
            System.setOut(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, StandardCharsets.UTF_8));
            System.setErr(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.err), true, StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            // Fall back to the default streams.
        }
    }
}
