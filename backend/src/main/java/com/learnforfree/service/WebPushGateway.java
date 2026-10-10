package com.learnforfree.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Security;

import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.stereotype.Component;

import com.learnforfree.config.AppProperties;

import nl.martijndwars.webpush.Notification;

/**
 * The real push sender, built on the Web Push protocol (RFC 8030, 8291 and 8292).
 * Without VAPID keys it stays disabled and reminders are simply not sent.
 */
@Component
class WebPushGateway implements PushGateway {

    /** How long a push service may hold an undelivered reminder: 12 hours. A late reminder is no longer useful. */
    private static final int TTL_SECONDS = 12 * 60 * 60;

    private final nl.martijndwars.webpush.PushService service;

    WebPushGateway(AppProperties props) throws GeneralSecurityException {
        AppProperties.Push cfg = props.push();
        if (cfg != null && cfg.enabled()) {
            if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
                Security.addProvider(new BouncyCastleProvider());
            }
            // Fails at startup if the keys are malformed, which is what we want for a setting that was explicitly configured.
            this.service = new nl.martijndwars.webpush.PushService(cfg.vapidPublicKey(), cfg.vapidPrivateKey(), cfg.subject());
        } else {
            this.service = null;
        }
    }

    @Override
    public boolean available() {
        return service != null;
    }

    @Override
    public int send(String endpoint, String p256dh, String authSecret, String payloadJson) throws Exception {
        if (service == null) throw new IllegalStateException("Push notifications are not configured");
        // Checked again here, so no stored address can reach the network unless it is a known push service.
        if (!PushEndpoints.isAllowed(endpoint)) throw new IllegalArgumentException("Endpoint is not a known push service");
        Notification notification = new Notification(endpoint, p256dh, authSecret,
                payloadJson.getBytes(StandardCharsets.UTF_8), TTL_SECONDS);
        return service.send(notification).getStatusLine().getStatusCode();
    }
}
