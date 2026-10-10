package com.learnforfree.service;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;

/**
 * The only addresses this server will send notifications to: the push services that browsers use.
 * A signed-in learner supplies the address when reminders are turned on, so it is checked before the
 * server ever contacts it. Without this check, any learner could make the server send requests to
 * arbitrary addresses (server-side request forgery).
 */
public final class PushEndpoints {

    private static final List<String> HOSTS = List.of(
            "fcm.googleapis.com",                   // Chrome, Edge, Opera and Android
            "updates.push.services.mozilla.com",    // Firefox
            "web.push.apple.com");                  // Safari (macOS, iPhone and iPad)
    private static final List<String> HOST_SUFFIXES = List.of(".notify.windows.com"); // legacy Edge on Windows

    private PushEndpoints() {
    }

    public static boolean isAllowed(String endpoint) {
        if (endpoint == null || endpoint.isEmpty() || endpoint.length() > 2048) return false;
        URI uri;
        try {
            uri = new URI(endpoint);
        } catch (URISyntaxException e) {
            return false;
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) return false;
        if (uri.getRawUserInfo() != null) return false;                 // no user:password@ tricks
        if (uri.getPort() != -1 && uri.getPort() != 443) return false;  // standard HTTPS port only
        String host = uri.getHost();
        if (host == null) return false;                                  // also rejects IP literals such as [::1]
        host = host.toLowerCase(Locale.ROOT);
        if (HOSTS.contains(host)) return true;
        return HOST_SUFFIXES.stream().anyMatch(host::endsWith);
    }
}
