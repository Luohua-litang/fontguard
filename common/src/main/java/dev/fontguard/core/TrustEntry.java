package dev.fontguard.core;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One trusted resource pack font set.
 *
 * @param fingerprint SHA-256 over all fonts of the pack, see {@link PackFingerprint}
 * @param packId      Minecraft pack id the fingerprint was first seen with, for diagnostics only
 * @param label       human readable pack name at the time of the decision
 * @param source      where the pack came from: {@code vanilla}, {@code server}, {@code file}, ...
 * @param addedAt     ISO-8601 instant of the decision
 */
public record TrustEntry(String fingerprint, String packId, String label, String source, String addedAt) {

    public Map<String, Object> toJson() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("fingerprint", fingerprint);
        map.put("packId", packId);
        map.put("label", label);
        map.put("source", source);
        map.put("addedAt", addedAt);
        return map;
    }

    public static TrustEntry fromJson(Object value) {
        Map<String, Object> map = Json.asObject(value);
        String fingerprint = Json.string(map, "fingerprint", null);
        if (fingerprint == null || fingerprint.length() != 64) {
            return null;
        }
        return new TrustEntry(
                fingerprint,
                Json.string(map, "packId", ""),
                Json.string(map, "label", ""),
                Json.string(map, "source", "file"),
                Json.string(map, "addedAt", ""));
    }
}
