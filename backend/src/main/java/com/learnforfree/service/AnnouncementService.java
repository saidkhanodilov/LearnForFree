package com.learnforfree.service;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.learnforfree.domain.Announcement;
import com.learnforfree.domain.Profile;
import com.learnforfree.repo.AnnouncementRepository;
import com.learnforfree.repo.ProfileRepository;
import com.learnforfree.security.CurrentUser;

/**
 * Announcements from the admin team. Each one appears in the app's announcements list, with an unread badge, and is
 * also sent as a push notification to the matching devices.
 */
@Service
public class AnnouncementService {

    /** Push notifications are short, so long announcements are cut down for the notification. */
    private static final int PUSH_BODY_LENGTH = 140;

    private final AnnouncementRepository announcements;
    private final ProfileRepository profiles;
    private final ReminderService reminders;

    public AnnouncementService(AnnouncementRepository announcements, ProfileRepository profiles,
                               ReminderService reminders) {
        this.announcements = announcements;
        this.profiles = profiles;
        this.reminders = reminders;
    }

    @Transactional
    public Views.AnnouncementView publish(AdminViews.AnnouncementRequest req, CurrentUser admin) {
        requireAdmin(admin);
        String link = cleanLink(req.link());
        String title = req.title().strip();
        String body = req.body().strip();
        Announcement saved = announcements.save(new Announcement(title, body, link, req.audience(), admin.id()));
        reminders.broadcastAsync(rolesFor(req.audience()), new ReminderService.Notice(title, shorten(body),
                link.isEmpty() ? "/dashboard" : link, "announcement-" + saved.getId()));
        return view(saved, false);
    }

    @Transactional(readOnly = true)
    public List<Views.AnnouncementView> history(CurrentUser admin) {
        requireAdmin(admin);
        return announcements.findTop100ByOrderByCreatedAtDesc().stream().map(a -> view(a, false)).toList();
    }

    /** The announcements a signed-in user may see, and how many are newer than their last visit to the list. */
    @Transactional(readOnly = true)
    public Views.AnnouncementFeed feed(CurrentUser user) {
        Profile p = profiles.findById(user.id()).orElseThrow(() -> ApiException.notFound("Profile"));
        Set<String> audiences = audiencesFor(user);
        Instant seen = p.getLastSeenAnnouncementsAt();
        List<Views.AnnouncementView> items = announcements.findTop50ByAudienceInOrderByCreatedAtDesc(audiences).stream()
                .map(a -> view(a, a.getCreatedAt().isAfter(seen))).toList();
        int unread = (int) announcements.countByAudienceInAndCreatedAtAfter(audiences, seen);
        return new Views.AnnouncementFeed(items, unread);
    }

    @Transactional
    public void markSeen(CurrentUser user) {
        Profile p = profiles.findById(user.id()).orElseThrow(() -> ApiException.notFound("Profile"));
        p.setLastSeenAnnouncementsAt(Instant.now());
    }

    // ---- rules -----------------------------------------------------------------

    /** Which audiences a user can see: everyone sees "all"; students and teachers also see their own group. */
    static Set<String> audiencesFor(CurrentUser user) {
        if (user.admin()) return Set.of("all", "students", "teachers");
        if (user.teacher()) return Set.of("all", "teachers");
        return Set.of("all", "students");
    }

    /** Which roles receive the push for an audience. Admins also count as teachers, so they hear teacher messages. */
    static List<String> rolesFor(String audience) {
        return switch (audience) {
            case "students" -> List.of("student");
            case "teachers" -> List.of("teacher", "admin");
            default -> List.of("student", "teacher", "admin");
        };
    }

    /** A link must be a page on this site, so an announcement can never send people to another website. */
    static String cleanLink(String link) {
        if (link == null || link.isBlank()) return "";
        String trimmed = link.strip();
        boolean sameSite = trimmed.startsWith("/") && !trimmed.startsWith("//") && !trimmed.contains("\\")
                && trimmed.chars().noneMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c));
        if (!sameSite) throw ApiException.badRequest("The link must be a page on this site, such as /dashboard");
        return trimmed;
    }

    static String shorten(String body) {
        return body.length() <= PUSH_BODY_LENGTH ? body : body.substring(0, PUSH_BODY_LENGTH - 1) + "…";
    }

    private static void requireAdmin(CurrentUser user) {
        if (!user.admin()) throw ApiException.forbidden("Only admins can send announcements");
    }

    private static Views.AnnouncementView view(Announcement a, boolean unread) {
        return new Views.AnnouncementView(a.getId(), a.getTitle(), a.getBody(), a.getLink(), a.getAudience(),
                a.getCreatedAt(), unread);
    }
}
