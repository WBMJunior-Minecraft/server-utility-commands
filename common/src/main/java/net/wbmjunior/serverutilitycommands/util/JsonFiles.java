package net.wbmjunior.serverutilitycommands.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.wbmjunior.serverutilitycommands.ServerUtilityCommands;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.Supplier;

/** Reads and writes the mod's JSON files. Writes go through a temp file, so a crash can't leave half a file. */
public final class JsonFiles {
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private JsonFiles() {}

    public static <T> T read(Path file, Class<T> type, Supplier<T> fallback) {
        if (file == null || !Files.exists(file)) return fallback.get();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            T value = GSON.fromJson(reader, type);
            return value == null ? fallback.get() : value;
        } catch (IOException | JsonParseException e) {
            // Keep the file aside first: the next save would otherwise replace it with the empty fallback.
            Path kept = keepAside(file);
            ServerUtilityCommands.LOG.error("Could not read {}, starting fresh. {}", file,
                    kept != null ? "The unreadable file was copied to " + kept.getFileName() + ", to fix by hand and put back"
                            : "It couldn't be copied aside, so copy it somewhere safe before the server saves", e);
            return fallback.get();
        }
    }

    /** Copies an unreadable file to name.unreadable-time next to it. Returns the copy, or null. */
    private static Path keepAside(Path file) {
        String stamp = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path copy = file.resolveSibling(file.getFileName() + ".unreadable-" + stamp);
        try {
            Files.copy(file, copy, StandardCopyOption.REPLACE_EXISTING);
            return copy;
        } catch (IOException e) {
            ServerUtilityCommands.LOG.error("Could not copy {} aside", file, e);
            return null;
        }
    }

    public static void write(Path file, Object value) {
        if (file == null) return;
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                GSON.toJson(value, writer);
            }
        } catch (IOException e) {
            ServerUtilityCommands.LOG.error("Could not write {}", file, e);
            return;
        }
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e2) {
                ServerUtilityCommands.LOG.error("Could not write {}", file, e2);
            }
        }
    }
}
