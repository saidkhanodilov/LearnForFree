package com.learnforfree.service;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Decides which inspected files may be stored. The detected type (from the
 * C++ inspector) must be allowed AND agree with the file's extension, so a
 * renamed executable or an HTML page posing as ".txt" never gets through.
 */
public final class FilePolicy {

    private FilePolicy() {
    }

    private static final Set<String> VIDEO_TYPES = Set.of("mp4", "webm", "mov");

    /** Detected type -> extensions it may carry. */
    private static final Map<String, Set<String>> RESOURCE_TYPES = Map.ofEntries(
            Map.entry("pdf", Set.of("pdf")),
            Map.entry("png", Set.of("png")),
            Map.entry("jpeg", Set.of("jpg", "jpeg")),
            Map.entry("gif", Set.of("gif")),
            Map.entry("webp", Set.of("webp")),
            Map.entry("zip", Set.of("zip", "docx", "xlsx", "pptx", "odt", "ods", "odp", "jar")),
            Map.entry("mp3", Set.of("mp3")),
            Map.entry("wav", Set.of("wav")),
            Map.entry("m4a", Set.of("m4a")),
            Map.entry("mp4", Set.of("mp4")),
            Map.entry("webm", Set.of("webm")),
            Map.entry("mov", Set.of("mov")),
            Map.entry("text", Set.of("txt", "md", "csv", "json", "xml", "yml", "yaml", "sql", "java", "kt",
                    "gradle", "properties", "c", "h", "cpp", "hpp", "cc", "py", "js", "ts", "css", "go", "rs",
                    "tf", "dockerfile", "ini", "toml", "log")));

    public static void checkVideo(NativeInspector.Result r, String fileName) {
        if (!VIDEO_TYPES.contains(r.type())) {
            throw ApiException.badRequest("Videos must be MP4, WebM or MOV files (detected: " + r.type() + ")");
        }
        checkExtension(r, fileName, Set.of(r.type()));
    }

    public static void checkResource(NativeInspector.Result r, String fileName) {
        if ("executable".equals(r.category())) {
            throw ApiException.badRequest("Executable files are not allowed");
        }
        Set<String> allowed = RESOURCE_TYPES.get(r.type());
        if (allowed == null) {
            throw ApiException.badRequest("This file type is not allowed (detected: " + r.type() + ")");
        }
        checkExtension(r, fileName, allowed);
    }

    /** The MIME type we store the file with. Text is always served as plain text. */
    public static String storedMime(NativeInspector.Result r) {
        return "text".equals(r.type()) ? "text/plain; charset=utf-8" : r.mime();
    }

    public static String extension(String fileName) {
        String name = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        if (name.equals("dockerfile")) return "dockerfile";
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1);
    }

    /** Keeps file names safe for storage paths and download headers. */
    public static String safeFileName(String original) {
        String name = original == null ? "" : original;
        name = name.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        name = name.replaceAll("[^A-Za-z0-9._-]", "_").replaceAll("_+", "_");
        while (name.startsWith(".")) name = name.substring(1);
        if (name.isBlank()) name = "file";
        return name.length() > 100 ? name.substring(name.length() - 100) : name;
    }

    private static void checkExtension(NativeInspector.Result r, String fileName, Set<String> allowed) {
        String ext = extension(fileName);
        if ("mov".equals(r.type()) && ext.equals("mp4")) return;  // many encoders label QuickTime as .mp4
        if (!allowed.contains(ext)) {
            throw ApiException.badRequest("File extension ." + ext + " does not match its content ("
                    + r.type() + ")");
        }
    }
}
