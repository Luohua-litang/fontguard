package dev.fontguard.core;

import java.util.Locale;
import java.util.Map;

/**
 * All user visible strings in one place, with a Chinese and an English variant.
 *
 * <p>Minecraft language codes such as {@code zh_cn} or {@code en_us} are mapped to one of the two
 * sets. Players who run any Chinese locale get Chinese, everyone else gets English.
 */
public final class Texts {

    public enum Key {
        NOTICE_BLOCKED,
        NOTICE_MULTI,
        SCREEN_TITLE,
        SCREEN_SUBTITLE,
        SCREEN_PACK,
        SCREEN_SOURCE_SERVER,
        SCREEN_SOURCE_FILE,
        SCREEN_SOURCE_MOD,
        SCREEN_SOURCE_VANILLA,
        SCREEN_FINGERPRINT,
        SCREEN_FILES,
        SCREEN_REMAINING,
        SCREEN_HINT,
        BUTTON_DENY,
        BUTTON_SESSION,
        BUTTON_TRUST,
        BUTTON_NEXT,
        TOOLTIP_DENY,
        TOOLTIP_SESSION,
        TOOLTIP_TRUST,
        CHAT_TRUSTED,
        CHAT_SESSION,
        CHAT_DENIED,
        CHAT_DISABLED,
        CHAT_MIXIN_MISSING,
        LOG_BLOCKED,
        LOG_TRUSTED,
        LOG_MIXIN_MISSING,
        COMMAND_STATUS
    }

    private static final Map<Key, String> ZH = Map.ofEntries(
            Map.entry(Key.NOTICE_BLOCKED,
                    "FontGuard 已拦截来自 %d 个资源包的 %d 个字体文件，未交给 FreeType 解析（防 minecraft2shell 类漏洞）。"),
            Map.entry(Key.NOTICE_MULTI,
                    "FontGuard：还有 %d 个资源包的字体待处理。"),
            Map.entry(Key.SCREEN_TITLE, "发现未信任的字体"),
            Map.entry(Key.SCREEN_SUBTITLE,
                    "资源包“%s”包含 %d 个字体文件。字体中的提示字节码可能触发 minecraft2shell 漏洞（远程代码执行），已暂时阻止加载。"),
            Map.entry(Key.SCREEN_PACK, "资源包：%s"),
            Map.entry(Key.SCREEN_SOURCE_SERVER, "来源：服务器下发"),
            Map.entry(Key.SCREEN_SOURCE_FILE, "来源：本地 resourcepacks 目录"),
            Map.entry(Key.SCREEN_SOURCE_MOD, "来源：模组内置"),
            Map.entry(Key.SCREEN_SOURCE_VANILLA, "来源：原版游戏"),
            Map.entry(Key.SCREEN_FINGERPRINT, "字体指纹：%s"),
            Map.entry(Key.SCREEN_FILES, "文件：%s"),
            Map.entry(Key.SCREEN_REMAINING, "还有 %d 个资源包待处理。"),
            Map.entry(Key.SCREEN_HINT, "只有在你确认该资源包可信时才允许；允许后字体会立即重新加载。"),
            Map.entry(Key.BUTTON_DENY, "拒绝"),
            Map.entry(Key.BUTTON_SESSION, "仅本次允许"),
            Map.entry(Key.BUTTON_TRUST, "永久信任"),
            Map.entry(Key.BUTTON_NEXT, "下一个"),
            Map.entry(Key.TOOLTIP_DENY, "保持拦截：该资源包的字体不会加载，下次启动会再问一次。"),
            Map.entry(Key.TOOLTIP_SESSION, "本次游戏内允许，退出后失效。"),
            Map.entry(Key.TOOLTIP_TRUST, "写入信任列表，以后同一指纹的字体直接加载。"),
            Map.entry(Key.CHAT_TRUSTED, "已信任“%s”，正在重新加载资源包。"),
            Map.entry(Key.CHAT_SESSION, "本次会话已允许“%s”，正在重新加载资源包。"),
            Map.entry(Key.CHAT_DENIED, "已拒绝“%s”，该资源包的字体不会加载。"),
            Map.entry(Key.CHAT_DISABLED, "已在配置中被关闭，本次不会拦截任何字体。"),
            Map.entry(Key.CHAT_MIXIN_MISSING,
                    "警告：防护注入点未生效，字体拦截处于失效状态。请把 logs/fontguard.log 发给作者。"),
            Map.entry(Key.LOG_BLOCKED, "blocked %d font file(s) from pack '%s' (%s), fingerprint %s"),
            Map.entry(Key.LOG_TRUSTED, "player allowed pack '%s' (%s), fingerprint %s, scope %s"),
            Map.entry(Key.LOG_MIXIN_MISSING, "mixin target missing, guard is inactive"),
            Map.entry(Key.COMMAND_STATUS, "FontGuard：%s，已信任 %d 条，本次会话拦截 %d 个包。")
    );

    private static final Map<Key, String> EN = Map.ofEntries(
            Map.entry(Key.NOTICE_BLOCKED,
                    "FontGuard blocked %d font file(s) from %d resource pack(s) before FreeType could parse them (minecraft2shell class of bugs)."),
            Map.entry(Key.NOTICE_MULTI,
                    "FontGuard: %d more resource pack(s) with fonts are waiting for a decision."),
            Map.entry(Key.SCREEN_TITLE, "Untrusted fonts found"),
            Map.entry(Key.SCREEN_SUBTITLE,
                    "Resource pack \"%s\" ships %d font file(s). Font hinting bytecode can trigger the minecraft2shell vulnerability (remote code execution), so loading was blocked for now."),
            Map.entry(Key.SCREEN_PACK, "Pack: %s"),
            Map.entry(Key.SCREEN_SOURCE_SERVER, "Source: sent by the server"),
            Map.entry(Key.SCREEN_SOURCE_FILE, "Source: local resourcepacks folder"),
            Map.entry(Key.SCREEN_SOURCE_MOD, "Source: bundled with a mod"),
            Map.entry(Key.SCREEN_SOURCE_VANILLA, "Source: vanilla game"),
            Map.entry(Key.SCREEN_FINGERPRINT, "Font fingerprint: %s"),
            Map.entry(Key.SCREEN_FILES, "Files: %s"),
            Map.entry(Key.SCREEN_REMAINING, "%d more pack(s) to review."),
            Map.entry(Key.SCREEN_HINT, "Only allow this if you trust the pack. Allowing reloads the resource packs immediately."),
            Map.entry(Key.BUTTON_DENY, "Deny"),
            Map.entry(Key.BUTTON_SESSION, "Allow once"),
            Map.entry(Key.BUTTON_TRUST, "Always trust"),
            Map.entry(Key.BUTTON_NEXT, "Next"),
            Map.entry(Key.TOOLTIP_DENY, "Keep blocking: these fonts stay disabled and you will be asked again next launch."),
            Map.entry(Key.TOOLTIP_SESSION, "Allow for this game session only."),
            Map.entry(Key.TOOLTIP_TRUST, "Store the fingerprint so the same fonts load without asking."),
            Map.entry(Key.CHAT_TRUSTED, "trusted \"%s\", reloading resource packs."),
            Map.entry(Key.CHAT_SESSION, "allowed \"%s\" for this session, reloading resource packs."),
            Map.entry(Key.CHAT_DENIED, "denied \"%s\", its fonts will not load."),
            Map.entry(Key.CHAT_DISABLED, "is disabled in the config, no fonts will be blocked."),
            Map.entry(Key.CHAT_MIXIN_MISSING,
                    "warning: the guard mixin is not active, font blocking is NOT protecting you. Please send logs/fontguard.log to the author."),
            Map.entry(Key.LOG_BLOCKED, "blocked %d font file(s) from pack '%s' (%s), fingerprint %s"),
            Map.entry(Key.LOG_TRUSTED, "player allowed pack '%s' (%s), fingerprint %s, scope %s"),
            Map.entry(Key.LOG_MIXIN_MISSING, "mixin target missing, guard is inactive"),
            Map.entry(Key.COMMAND_STATUS, "FontGuard: %s, %d trusted entries, %d pack(s) blocked this session.")
    );

    private final Map<Key, String> messages;
    private final boolean chinese;

    private Texts(Map<Key, String> messages, boolean chinese) {
        this.messages = messages;
        this.chinese = chinese;
    }

    public static Texts forLanguage(String languageCode) {
        String code = languageCode == null ? "" : languageCode.toLowerCase(Locale.ROOT);
        boolean chinese = code.startsWith("zh") || code.contains("chinese");
        return chinese ? new Texts(ZH, true) : new Texts(EN, false);
    }

    public static Texts chinese() {
        return new Texts(ZH, true);
    }

    public static Texts english() {
        return new Texts(EN, false);
    }

    public boolean isChinese() {
        return chinese;
    }

    public String get(Key key, Object... args) {
        String pattern = messages.getOrDefault(key, key.name());
        if (args == null || args.length == 0) {
            return pattern;
        }
        return String.format(Locale.ROOT, pattern, args);
    }
}
