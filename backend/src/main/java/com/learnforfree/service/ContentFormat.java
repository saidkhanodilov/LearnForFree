package com.learnforfree.service;

import java.net.URI;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;

/** Markdown rendering, slugs and video-link normalisation. */
public final class ContentFormat {

    private ContentFormat() {
    }

    private static final List<org.commonmark.Extension> EXTENSIONS = List.of(TablesExtension.create());
    private static final Parser PARSER = Parser.builder().extensions(EXTENSIONS).build();
    // escapeHtml: raw HTML inside Markdown is shown as text, never executed.
    // sanitizeUrls: javascript:/data: links are neutralised.
    private static final HtmlRenderer RENDERER = HtmlRenderer.builder()
            .extensions(EXTENSIONS)
            .escapeHtml(true)
            .sanitizeUrls(true)
            .build();

    public static String markdownToHtml(String markdown) {
        if (markdown == null || markdown.isBlank()) return "";
        return RENDERER.render(PARSER.parse(markdown));
    }

    public static String slugify(String text) {
        String s = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replace("c++", "cpp")
                .replace("c#", "csharp")
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+|-+$)", "");
        if (s.length() > 60) s = s.substring(0, 60).replaceAll("-+$", "");
        return s.isEmpty() ? "skill" : s;
    }

    private static final Pattern YT_ID = Pattern.compile("^[A-Za-z0-9_-]{6,20}$");
    private static final Pattern VIMEO_ID = Pattern.compile("^[0-9]{3,15}$");

    /**
     * Converts a YouTube or Vimeo link into a privacy-friendly embed URL.
     * Anything else is rejected so the page never frames an arbitrary site.
     */
    public static String toEmbedUrl(String link) {
        if (link == null || link.isBlank()) return null;
        URI uri;
        try {
            uri = URI.create(link.strip());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("That video link is not a valid URL");
        }
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT).replaceFirst("^(www\\.|m\\.)", "");
        String path = uri.getPath() == null ? "" : uri.getPath();
        String id = null;
        int start = 0;

        switch (host) {
            case "youtube.com", "youtube-nocookie.com" -> {
                if (path.equals("/watch")) id = queryParam(uri, "v");
                else if (path.startsWith("/embed/") || path.startsWith("/shorts/") || path.startsWith("/live/"))
                    id = path.substring(path.indexOf('/', 1) + 1);
                start = parseStart(queryParam(uri, "t"));
            }
            case "youtu.be" -> {
                id = path.length() > 1 ? path.substring(1) : null;
                start = parseStart(queryParam(uri, "t"));
            }
            case "vimeo.com", "player.vimeo.com" -> {
                String[] parts = path.split("/");
                String last = parts.length == 0 ? "" : parts[parts.length - 1];
                if (VIMEO_ID.matcher(last).matches()) return "https://player.vimeo.com/video/" + last;
                throw ApiException.badRequest("Could not find the Vimeo video id in that link");
            }
            default -> throw ApiException.badRequest("Only YouTube and Vimeo links can be embedded");
        }
        if (id == null || !YT_ID.matcher(id).matches()) {
            throw ApiException.badRequest("Could not find the YouTube video id in that link");
        }
        return "https://www.youtube-nocookie.com/embed/" + id + (start > 0 ? "?start=" + start : "");
    }

    private static String queryParam(URI uri, String name) {
        String q = uri.getRawQuery();
        if (q == null) return null;
        for (String pair : q.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(name)) return pair.substring(eq + 1);
        }
        return null;
    }

    private static final Pattern TIME = Pattern.compile("^(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s?)?$");

    private static int parseStart(String t) {
        if (t == null) return 0;
        Matcher m = TIME.matcher(t);
        if (!m.matches()) return 0;
        int h = m.group(1) == null ? 0 : Integer.parseInt(m.group(1));
        int min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        int s = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
        return h * 3600 + min * 60 + s;
    }
}
