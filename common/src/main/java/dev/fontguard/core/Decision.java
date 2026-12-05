package dev.fontguard.core;

/** Result of asking the guard whether a pack's fonts may be handed to FreeType. */
public enum Decision {
    /** Trusted by the persistent store (or the guard is disabled). */
    ALLOW,
    /** Trusted for this game session only. */
    ALLOW_SESSION,
    /** Not trusted: the pack's font providers must be replaced by an empty provider. */
    BLOCK
}
