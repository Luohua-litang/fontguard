package dev.fontguard.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Loader independent policy engine.
 *
 * <p>The loader is responsible for discovering which pack a font belongs to and for producing a
 * {@link PackInfo} with a fingerprint. This class only decides: allow, allow for this session, or
 * block; and it remembers what the player already answered.
 */
public final class FontGuardCore {

    private final Config config;
    private volatile TrustStore trust;
    private final FontGuardLog log;

    private final Set<String> sessionTrusted = new LinkedHashSet<>();
    private final Map<String, PackInfo> blocked = new LinkedHashMap<>();
    private final Set<String> prompted = new LinkedHashSet<>();
    private final Set<String> denied = new LinkedHashSet<>();
    private final Set<String> sessionBlockedFingerprints = new LinkedHashSet<>();

    private boolean mixinActive = true;

    public FontGuardCore(Config config, TrustStore trust, FontGuardLog log) {
        this.config = config;
        this.trust = trust;
        this.log = log;
    }

    public synchronized Decision decide(PackInfo info) {
        if (info == null || info.fingerprint() == null) {
            return Decision.ALLOW;
        }
        if (!config.enabled() || !mixinActive) {
            return Decision.ALLOW;
        }
        String fingerprint = info.fingerprint();
        if (trust.isTrusted(fingerprint)) {
            return Decision.ALLOW;
        }
        if (sessionTrusted.contains(fingerprint)) {
            return Decision.ALLOW_SESSION;
        }
        blocked.put(fingerprint, info);
        sessionBlockedFingerprints.add(fingerprint);
        return Decision.BLOCK;
    }

    public synchronized void noteBlocked(PackInfo info) {
        if (info != null && info.fingerprint() != null) {
            blocked.put(info.fingerprint(), info);
            sessionBlockedFingerprints.add(info.fingerprint());
        }
    }

    /** Packs that were blocked and not yet answered in this session, oldest first. */
    public synchronized List<PackInfo> pendingPrompts() {
        List<PackInfo> pending = new ArrayList<>();
        for (Map.Entry<String, PackInfo> entry : blocked.entrySet()) {
            if (!prompted.contains(entry.getKey()) && !denied.contains(entry.getKey())) {
                pending.add(entry.getValue());
            }
        }
        return pending;
    }

    public synchronized void markPrompted(PackInfo info) {
        if (info != null) {
            prompted.add(info.fingerprint());
        }
    }

    public synchronized void allowForSession(PackInfo info) {
        if (info == null) {
            return;
        }
        grantSession(info);
        log.info(Texts.english().get(Texts.Key.LOG_TRUSTED, info.label(), info.packId(), info.fingerprint(), "session"));
    }

    private void grantSession(PackInfo info) {
        sessionTrusted.add(info.fingerprint());
        blocked.remove(info.fingerprint());
        sessionBlockedFingerprints.remove(info.fingerprint());
    }

    public synchronized void allowForever(PackInfo info) {
        if (info == null) {
            return;
        }
        String source = info.source() == null ? "file" : info.source();
        trust.trust(info, source);
        grantSession(info);
        log.info(Texts.english().get(Texts.Key.LOG_TRUSTED, info.label(), info.packId(), info.fingerprint(), "permanent"));
    }

    public synchronized void deny(PackInfo info) {
        if (info == null) {
            return;
        }
        denied.add(info.fingerprint());
        blocked.put(info.fingerprint(), info);
        sessionBlockedFingerprints.add(info.fingerprint());
        log.info(Texts.english().get(Texts.Key.LOG_BLOCKED, info.fontCount(), info.label(), info.packId(), info.shortFingerprint()));
    }

    public synchronized List<PackInfo> blockedThisSession() {
        return new ArrayList<>(blocked.values());
    }

    public synchronized int blockedCount() {
        return sessionBlockedFingerprints.size();
    }

    public synchronized void setMixinActive(boolean active) {
        this.mixinActive = active;
        if (!active) {
            log.error(Texts.english().get(Texts.Key.LOG_MIXIN_MISSING));
        }
    }

    public boolean isMixinActive() {
        return mixinActive;
    }

    public Config config() {
        return config;
    }

    public TrustStore trust() {
        return trust;
    }

    /** Swaps in a freshly loaded trust store, for example after the player edited it by hand. */
    public synchronized void replaceTrustStore(TrustStore replacement) {
        if (replacement != null) {
            this.trust = replacement;
        }
    }

    public FontGuardLog log() {
        return log;
    }
}
