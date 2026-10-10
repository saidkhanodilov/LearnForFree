package com.learnforfree.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.learnforfree.domain.Profile;
import com.learnforfree.domain.PushSubscription;
import com.learnforfree.repo.ProfileRepository;
import com.learnforfree.repo.PushSubscriptionRepository;

import tools.jackson.databind.ObjectMapper;

/**
 * A learner's reminder settings and their devices, plus delivery of messages to devices: personal daily
 * reminders, test messages and announcement broadcasts.
 */
@Service
public class ReminderService {

    private static final Logger log = LoggerFactory.getLogger(ReminderService.class);

    /** Most devices kept per learner. Older unused ones are dropped first. */
    static final int MAX_DEVICES = 10;
    private static final Pattern KEY = Pattern.compile("^[A-Za-z0-9_-]{16,256}$");

    /** What a notification says. The service worker displays it as plain text. */
    public record Notice(String title, String body, String url, String tag) {
    }

    private final ProfileRepository profiles;
    private final PushSubscriptionRepository subscriptions;
    private final PushGateway gateway;
    private final ObjectMapper json;

    public ReminderService(ProfileRepository profiles, PushSubscriptionRepository subscriptions,
                           PushGateway gateway, ObjectMapper json) {
        this.profiles = profiles;
        this.subscriptions = subscriptions;
        this.gateway = gateway;
        this.json = json;
    }

    public boolean available() {
        return gateway.available();
    }

    @Transactional(readOnly = true)
    public Views.Reminders status(UUID userId) {
        Profile p = profiles.findById(userId).orElseThrow(() -> ApiException.notFound("Profile"));
        return new Views.Reminders(gateway.available(), p.isRemindersEnabled(), p.getReminderHour(),
                subscriptions.countByUserId(userId));
    }

    @Transactional
    public void savePreferences(UUID userId, boolean enabled, int hour, String timeZone) {
        Profile p = profiles.findById(userId).orElseThrow(() -> ApiException.notFound("Profile"));
        ZoneId zone = TimeZones.parseOrUtc(timeZone);
        p.setTimeZone(zone.getId());
        p.setReminderHour(hour);
        p.setRemindersEnabled(enabled);
        // Switching reminders on after today's reminder time should not ping straight away.
        if (enabled && ZonedDateTime.now(zone).getHour() >= hour) {
            p.setLastRemindedOn(LocalDate.now(zone));
        }
    }

    @Transactional
    public void subscribe(UUID userId, String endpoint, String p256dh, String authSecret) {
        if (!PushEndpoints.isAllowed(endpoint)) {
            throw ApiException.badRequest("This browser's notification service is not supported");
        }
        if (!KEY.matcher(p256dh).matches() || !KEY.matcher(authSecret).matches()) {
            throw ApiException.badRequest("The notification keys are not valid");
        }
        subscriptions.findByEndpoint(endpoint).ifPresentOrElse(
                existing -> existing.reassignTo(userId, p256dh, authSecret),
                () -> subscriptions.save(new PushSubscription(userId, endpoint, p256dh, authSecret)));

        List<PushSubscription> mine = subscriptions.findByUserIdOrderByCreatedAtAsc(userId);
        if (mine.size() > MAX_DEVICES) subscriptions.deleteAll(mine.subList(0, mine.size() - MAX_DEVICES));
    }

    @Transactional
    public void unsubscribe(UUID userId, String endpoint) {
        subscriptions.deleteByUserIdAndEndpoint(userId, endpoint);
    }

    /** A test message to this learner's devices, so they can check that notifications arrive. */
    public int sendTest(UUID userId) {
        return deliver(userId, new Notice("LearnForFree", "Notifications are on. We will remind you at your chosen time.",
                "/dashboard", "test"));
    }

    /** Sends the notice to every device one learner has enabled. Returns how many devices accepted it. */
    public int deliver(UUID userId, Notice notice) {
        if (!gateway.available()) return 0;
        return sendToDevices(subscriptions.findByUserId(userId), payloadOf(notice));
    }

    /**
     * Sends an announcement to every device whose owner has one of the given roles. Runs on a background thread,
     * so an admin's request returns straight away even when there are many devices.
     */
    @Async
    public void broadcastAsync(Collection<String> roles, Notice notice) {
        if (!gateway.available()) return;
        int accepted = sendToDevices(subscriptions.findForRoles(roles), payloadOf(notice));
        log.info("Announcement pushed to {} device(s)", accepted);
    }

    private int sendToDevices(List<PushSubscription> devices, String payload) {
        int accepted = 0;
        for (PushSubscription device : devices) {
            try {
                int status = gateway.send(device.getEndpoint(), device.getP256dh(), device.getAuthSecret(), payload);
                if (status == 404 || status == 410) {
                    // The device uninstalled the app or revoked permission, so forget it.
                    subscriptions.deleteByEndpoint(device.getEndpoint());
                } else if (status / 100 == 2) {
                    accepted++;
                } else {
                    log.warn("Push service answered {} for one device", status);
                }
            } catch (Exception e) {
                // The endpoint is effectively a secret, so it is never written to the log.
                log.warn("Could not reach the push service: {}", e.getClass().getSimpleName());
            }
        }
        return accepted;
    }

    private String payloadOf(Notice notice) {
        return json.writeValueAsString(notice);
    }
}
