package dev.fontguard.core;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Dependency free test suite for the loader independent core.
 *
 * <p>JUnit would be nicer, but the whole point of this project is to be verifiable on a machine
 * without network access, so the tests are a plain {@code main} and run with {@code java -cp}.
 * Run with {@code ./gradlew :common:selfTest} or {@code java -cp ... dev.fontguard.core.SelfTest}.
 */
public final class SelfTest {

    private static int passed;
    private static int failed;

    public static void main(String[] args) throws Exception {
        Path temp = Files.createTempDirectory("fontguard-test");
        try {
            scanning(temp);
            fingerprints();
            trustStore(temp);
            coreBehaviour(temp);
            configBehaviour(temp);
            jsonBehaviour();
            textsBehaviour();
        } finally {
            deleteRecursively(temp);
        }
        System.out.println();
        System.out.println("SelfTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }

    // ------------------------------------------------------------------ tests

    private static void scanning(Path temp) throws IOException {
        Path zip = temp.resolve("pack.zip");
        writeZip(zip, new LinkedHashMap<>(Map.of(
                "assets/demo/font/a.ttf", new byte[]{1, 2, 3},
                "assets/demo/font/b.OTF", new byte[]{4, 5},
                "assets/demo/font/c.ttc", new byte[]{6},
                "assets/demo/font/d.otc", new byte[]{7},
                "assets/demo/font/default.json", "{}".getBytes(StandardCharsets.UTF_8),
                "assets/demo/textures/x.png", new byte[]{8},
                "__MACOSX/assets/demo/font/._a.ttf", new byte[]{9},
                "assets/demo/.DS_Store", new byte[]{10})));

        List<FontAsset> assets = FontScanner.scan(zip);
        check("scanner finds four fonts", assets.size() == 4);
        check("scanner sorts by path", assets.get(0).path().equals("assets/demo/font/a.ttf"));
        check("scanner keeps original case", assets.get(1).path().endsWith("b.OTF"));
        check("scanner ignores __MACOSX", assets.stream().noneMatch(a -> a.path().contains("__MACOSX")));
        check("scanner ignores .DS_Store", assets.stream().noneMatch(a -> a.path().contains("DS_Store")));
        check("scanner hashes content", assets.get(0).sha256().length() == 64);

        Path dir = temp.resolve("dir");
        Files.createDirectories(dir.resolve("assets/x/font"));
        Files.write(dir.resolve("assets/x/font/foo.ttf"), new byte[]{1});
        List<FontAsset> dirAssets = FontScanner.scan(dir);
        check("scanner handles directories", dirAssets.size() == 1 && dirAssets.get(0).size() == 1);
    }

    private static void fingerprints() {
        FontAsset a = new FontAsset("assets/a.ttf", "a".repeat(64), 10);
        FontAsset b = new FontAsset("assets/b.ttf", "b".repeat(64), 20);
        String first = PackFingerprint.of(List.of(a, b));
        String second = PackFingerprint.of(new ArrayList<>(List.of(b, a)));
        check("fingerprint is order independent", first.equals(second));
        check("fingerprint is 64 hex chars", first != null && first.length() == 64);
        check("fingerprint of no fonts is null", PackFingerprint.of(List.of()) == null);

        FontAsset changed = new FontAsset("assets/a.ttf", "c".repeat(64), 10);
        check("fingerprint changes with bytes",
                !PackFingerprint.of(List.of(a)).equals(PackFingerprint.of(List.of(changed))));
    }

    private static void trustStore(Path temp) throws IOException {
        Path file = temp.resolve("trust.json");
        FontGuardLog log = FontGuardLog.silent();
        TrustStore store = TrustStore.load(file, log);
        PackInfo pack = pack("file/demo.zip", "demo", "server", "f".repeat(64), 2);
        store.trust(pack, "server");
        check("trust store trusts after add", store.isTrusted("f".repeat(64)));

        TrustStore reloaded = TrustStore.load(file, log);
        check("trust store persists", reloaded.isTrusted("f".repeat(64)));
        check("trust store keeps label",
                "demo".equals(reloaded.find("f".repeat(64)).orElseThrow().label()));

        check("trust store revokes", reloaded.revoke("f".repeat(64)));
        check("revoke persists", !TrustStore.load(file, log).isTrusted("f".repeat(64)));

        Path broken = temp.resolve("broken.json");
        Files.writeString(broken, "{ this is not json");
        check("corrupt trust store fails closed", TrustStore.load(broken, log).entries().isEmpty());
    }

    private static void coreBehaviour(Path temp) {
        FontGuardLog log = FontGuardLog.silent();
        Config config = Config.load(temp.resolve("config.json"), log);
        TrustStore store = TrustStore.load(temp.resolve("core-trust.json"), log);
        FontGuardCore core = new FontGuardCore(config, store, log);

        PackInfo demo = pack("file/demo.zip", "Demo", "file", "a".repeat(64), 1);
        check("unknown pack is blocked", core.decide(demo) == Decision.BLOCK);
        check("blocked pack is queued for prompt", core.pendingPrompts().size() == 1);

        core.markPrompted(demo);
        check("prompted pack leaves the queue", core.pendingPrompts().isEmpty());

        core.allowForSession(demo);
        check("session allow is honoured", core.decide(demo) == Decision.ALLOW_SESSION);

        PackInfo other = pack("server/other", "Other", "server", "b".repeat(64), 3);
        core.allowForever(other);
        check("permanent allow is persisted", store.isTrusted("b".repeat(64)));
        check("permanent allow returns ALLOW", core.decide(other) == Decision.ALLOW);

        PackInfo denied = pack("file/denied.zip", "Denied", "file", "c".repeat(64), 1);
        core.decide(denied);
        core.deny(denied);
        check("denied pack is not queued again", core.pendingPrompts().isEmpty());
        check("denied pack stays blocked", core.decide(denied) == Decision.BLOCK);

        FontGuardCore disabled = new FontGuardCore(disabledConfig(temp.resolve("disabled.json"), log),
                store, log);
        check("disabled guard allows everything",
                disabled.decide(pack("x", "x", "file", "d".repeat(64), 1)) == Decision.ALLOW);
    }

    private static void configBehaviour(Path temp) {
        FontGuardLog log = FontGuardLog.silent();
        Config config = Config.load(temp.resolve("defaults.json"), log);
        check("guard on by default", config.enabled());
        check("chat notice on by default", config.chatNotice());
        check("all four formats blocked by default", config.blockedFormats().size() == 4);
        check("formats are case insensitive", config.isBlockedFormat("assets/x/font/A.TTF"));
        check("non fonts are not blocked", !config.isBlockedFormat("assets/x/font/a.png"));
        check("config file is written", Files.exists(temp.resolve("defaults.json")));
    }

    private static void jsonBehaviour() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("name", "带引号 \"和换行\n");
        root.put("count", 3);
        root.put("ratio", 1.5);
        root.put("flag", true);
        root.put("list", List.of("a", "b"));
        String text = Json.write(root);
        Map<String, Object> parsed = Json.parseObject(text);
        check("json keeps strings", root.get("name").equals(parsed.get("name")));
        check("json keeps ints", Json.integer(parsed, "count", -1) == 3);
        check("json keeps booleans", Json.bool(parsed, "flag", false));
        check("json keeps lists", Json.stringList(parsed, "list", List.of()).equals(List.of("a", "b")));
    }

    private static void textsBehaviour() {
        check("chinese deny button", "拒绝".equals(Texts.chinese().get(Texts.Key.BUTTON_DENY)));
        check("english deny button", "Deny".equals(Texts.english().get(Texts.Key.BUTTON_DENY)));
        check("zh_cn maps to chinese", Texts.forLanguage("zh_cn").isChinese());
        check("en_us maps to english", !Texts.forLanguage("en_us").isChinese());
        check("null language does not crash", Texts.forLanguage(null) != null);
        check("format args are applied",
                Texts.english().get(Texts.Key.SCREEN_PACK, "demo").contains("demo"));
    }

    // ---------------------------------------------------------------- helpers

    private static Config disabledConfig(Path path, FontGuardLog log) {
        Config config = Config.load(path, log);
        config.setEnabled(false);
        return config;
    }

    private static PackInfo pack(String id, String label, String source, String fingerprint, int count) {
        return new PackInfo(id, label, source, fingerprint, count, List.of("assets/x/font/a.ttf"));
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

    private static void writeZip(Path file, Map<String, byte[]> entries) throws IOException {
        try (OutputStream out = Files.newOutputStream(file);
             ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
    }

    private static void deleteRecursively(Path path) {
        try (var stream = Files.walk(path)) {
            stream.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // best effort
                }
            });
        } catch (IOException ignored) {
            // best effort
        }
    }

    private SelfTest() {
    }
}
