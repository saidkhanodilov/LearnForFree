package com.learnforfree;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.learnforfree.service.PushEndpoints;

class PushEndpointsTest {

    @Test
    void knownBrowserPushServicesAreAllowed() {
        assertThat(PushEndpoints.isAllowed("https://fcm.googleapis.com/fcm/send/abc123")).isTrue();
        assertThat(PushEndpoints.isAllowed("https://updates.push.services.mozilla.com/wpush/v2/xyz")).isTrue();
        assertThat(PushEndpoints.isAllowed("https://web.push.apple.com/QpCcUpg")).isTrue();
        assertThat(PushEndpoints.isAllowed("https://db5p.notify.windows.com/?token=abc")).isTrue();
    }

    @Test
    void anythingElseIsRefused() {
        assertThat(PushEndpoints.isAllowed(null)).isFalse();
        assertThat(PushEndpoints.isAllowed("")).isFalse();
        assertThat(PushEndpoints.isAllowed("http://fcm.googleapis.com/fcm/send/abc")).isFalse();      // not HTTPS
        assertThat(PushEndpoints.isAllowed("https://evil.example/fcm/send/abc")).isFalse();          // unknown host
        assertThat(PushEndpoints.isAllowed("https://fcm.googleapis.com.evil.example/x")).isFalse();  // lookalike host
        assertThat(PushEndpoints.isAllowed("https://fcm.googleapis.com@evil.example/x")).isFalse();  // user-info trick
        assertThat(PushEndpoints.isAllowed("https://169.254.169.254/latest/meta-data")).isFalse();   // cloud metadata
        assertThat(PushEndpoints.isAllowed("https://127.0.0.1/admin")).isFalse();                    // this server
        assertThat(PushEndpoints.isAllowed("https://[::1]/admin")).isFalse();                        // IPv6 loopback
        assertThat(PushEndpoints.isAllowed("https://fcm.googleapis.com:8443/fcm/send/abc")).isFalse(); // other port
        assertThat(PushEndpoints.isAllowed("https://fcm.googleapis.com/" + "a".repeat(2100))).isFalse(); // too long
    }
}
