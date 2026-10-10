package com.learnforfree.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.learnforfree.domain.Profile;
import com.learnforfree.repo.ProfileRepository;

/**
 * Sends the daily learning reminder. Each learner gets at most one reminder per
 * local day: it goes out at the first check after their chosen hour, and only if
 * they have not learned anything yet that day.
 */
@Component
public class ReminderDispatcher {

    private static final Logger log = LoggerFactory.getLogger(ReminderDispatcher.class);

    private final ProfileRepository profiles;
    private final ReminderService reminders;
    private final ProgressService progress;

    public ReminderDispatcher(ProfileRepository profiles, ReminderService reminders, ProgressService progress) {
        this.profiles = profiles;
        this.reminders = reminders;
        this.progress = progress;
    }

    @Scheduled(fixedDelayString = "${lff.push.check-every:PT5M}", initialDelayString = "PT1M")
    public void run() {
        int sent = sendDue(Instant.now());
        if (sent > 0) log.info("Sent {} daily reminder(s)", sent);
    }

    /** Sends every reminder that is due at the given moment. Returns how many learners were reminded. */
    public int sendDue(Instant now) {
        if (!reminders.available()) return 0;
        int sent = 0;
        for (Profile p : profiles.findRemindable()) {
            try {
                if (remindIfDue(p, now)) sent++;
            } catch (RuntimeException e) {
                // One learner's failure must not stop the reminders for everyone else.
                log.warn("Reminder skipped for one learner: {}", e.getClass().getSimpleName());
            }
        }
        return sent;
    }

    private boolean remindIfDue(Profile p, Instant now) {
        ZoneId zone = TimeZones.parseOrUtc(p.getTimeZone());
        ZonedDateTime local = now.atZone(zone);
        if (!pastReminderTime(local, p.getReminderHour(), p.getLastRemindedOn())) return false;

        // Claim today before doing anything else. Only one app instance can win the claim.
        LocalDate today = local.toLocalDate();
        if (profiles.claimReminder(p.getId(), today) == 0) return false;

        // Decided once, at the reminder time: a learner who has already learned today gets no reminder.
        ProgressService.Pulse pulse = progress.pulse(p.getId(), zone);
        if (pulse.activeDays().contains(today)) return false;

        reminders.deliver(p.getId(), noticeFor(pulse.streak()));
        return true;
    }

    /** True once the learner's chosen hour has started today and no reminder has gone out yet today. */
    public static boolean pastReminderTime(ZonedDateTime local, int reminderHour, LocalDate lastRemindedOn) {
        LocalDate today = local.toLocalDate();
        return local.getHour() >= reminderHour && (lastRemindedOn == null || lastRemindedOn.isBefore(today));
    }

    static ReminderService.Notice noticeFor(int streak) {
        if (streak > 0) {
            return new ReminderService.Notice("Keep your streak going",
                    streak + "-day streak is waiting. One lesson keeps it alive.", "/dashboard", "daily-reminder");
        }
        return new ReminderService.Notice("Start a learning streak today",
                "One short lesson is all it takes to begin.", "/dashboard", "daily-reminder");
    }
}
