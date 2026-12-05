package dev.fontguard.core;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Minimal logger. Writes to {@code logs/fontguard.log} and mirrors to stdout so the CLI output is
 * useful as well.
 */
public final class FontGuardLog {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    private final Path file;
    private final PrintStream console;
    private final boolean mirror;

    private FontGuardLog(Path file, PrintStream console, boolean mirror) {
        this.file = file;
        this.console = console;
        this.mirror = mirror;
    }

    public static FontGuardLog file(Path file, PrintStream console) {
        return new FontGuardLog(file, console, true);
    }

    public static FontGuardLog console(PrintStream console) {
        return new FontGuardLog(null, console, true);
    }

    public static FontGuardLog silent() {
        return new FontGuardLog(null, System.out, false);
    }

    public void info(String message) {
        write("INFO", message);
    }

    public void warn(String message) {
        write("WARN", message);
    }

    public void error(String message) {
        write("ERROR", message);
    }

    public void error(String message, Throwable throwable) {
        write("ERROR", message + ": " + throwable);
    }

    private synchronized void write(String level, String message) {
        String line = "[%s] [%s] %s".formatted(TIME.format(Instant.now()), level, message);
        if (mirror && console != null) {
            console.println(line);
        }
        if (file != null) {
            try {
                Path parent = file.toAbsolutePath().getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                Files.writeString(file, line + System.lineSeparator(),
                        StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.CREATE,
                        java.nio.file.StandardOpenOption.APPEND);
            } catch (IOException ignored) {
                // Logging must never break the guard.
            }
        }
    }
}
