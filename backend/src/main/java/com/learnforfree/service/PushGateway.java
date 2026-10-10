package com.learnforfree.service;

/**
 * Sends one message to one browser's push service. An interface so the rest of
 * the app, and the tests, never depend on the network.
 */
public interface PushGateway {

    /** True when VAPID keys are configured, so messages can be sent at all. */
    boolean available();

    /** Sends the payload. Returns the push service's HTTP status: 201 means accepted, 404 or 410 means the device is gone. */
    int send(String endpoint, String p256dh, String authSecret, String payloadJson) throws Exception;
}
