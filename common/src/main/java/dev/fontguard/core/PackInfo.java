package dev.fontguard.core;

import java.util.List;

/**
 * Everything the guard knows about one resource pack that ships fonts.
 *
 * @param packId      Minecraft pack id, for example {@code file/myfont.zip} or {@code server/abc}
 * @param label       display name of the pack
 * @param source      origin category: {@code vanilla}, {@code mod}, {@code server}, {@code file}
 * @param fingerprint hash over all font files of the pack
 * @param fontCount   number of font files found
 * @param files       a few sample paths, for the prompt UI and logs
 */
public record PackInfo(String packId, String label, String source, String fingerprint, int fontCount, List<String> files) {

    public PackInfo {
        files = files == null ? List.of() : List.copyOf(files);
    }

    public String fileSummary() {
        if (files.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(files.size(), 4); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(files.get(i));
        }
        if (files.size() > 4) {
            sb.append(" (+").append(files.size() - 4).append(")");
        }
        return sb.toString();
    }

    public String shortFingerprint() {
        return fingerprint == null || fingerprint.length() < 16 ? String.valueOf(fingerprint) : fingerprint.substring(0, 16);
    }

    /** Returns a copy with a player friendly name, used when persisting a trust decision. */
    public PackInfo withLabel(String newLabel) {
        return new PackInfo(packId, newLabel, source, fingerprint, fontCount, files);
    }
}
