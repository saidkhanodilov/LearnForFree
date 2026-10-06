package com.learnforfree.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.learnforfree.config.AppProperties;
import com.learnforfree.domain.Profile;
import com.learnforfree.repo.ProfileRepository;

@Service
public class ProfileService {

    private static final Logger log = LoggerFactory.getLogger(ProfileService.class);
    private static final Duration SEEN_RESOLUTION = Duration.ofMinutes(10);

    private final ProfileRepository profiles;
    private final AppProperties props;

    public ProfileService(ProfileRepository profiles, AppProperties props) {
        this.profiles = profiles;
        this.props = props;
    }

    /**
     * Returns the profile for a verified token, creating it on first sign-in.
     * Emails listed in LFF_ADMIN_EMAILS are promoted to admin; Supabase only
     * issues tokens after the email address has been confirmed.
     */
    @Transactional
    public Profile syncFromToken(Jwt jwt) {
        UUID id = UUID.fromString(jwt.getSubject());
        String email = Objects.requireNonNullElse(jwt.getClaimAsString("email"), "").toLowerCase(Locale.ROOT);

        Profile profile = profiles.findById(id).orElse(null);
        if (profile == null) {
            // "on conflict do nothing" makes parallel first requests safe.
            profiles.insertIfMissing(id, email, nameFrom(jwt));
            profile = profiles.findById(id).orElseThrow();
            log.info("New learner joined: {}", id);
        }

        if (!profile.getEmail().equals(email)) profile.setEmail(email);
        if (!profile.isAdmin() && props.adminEmailSet().contains(email)) {
            profile.setRole(Profile.ROLE_ADMIN);
            log.info("Promoted {} to admin (LFF_ADMIN_EMAILS)", id);
        }
        Instant now = Instant.now();
        if (profile.getLastSeenAt().isBefore(now.minus(SEEN_RESOLUTION))) profile.setLastSeenAt(now);
        return profile;
    }

    @Transactional(readOnly = true)
    public Profile get(UUID id) {
        return profiles.findById(id).orElseThrow(() -> ApiException.notFound("Profile"));
    }

    @Transactional
    public Profile updateName(UUID id, String fullName) {
        Profile profile = get(id);
        profile.setFullName(fullName.strip());
        return profile;
    }

    private static String nameFrom(Jwt jwt) {
        Object meta = jwt.getClaims().get("user_metadata");
        if (meta instanceof Map<?, ?> m && m.get("full_name") instanceof String name) {
            String clean = name.strip();
            return clean.length() > 80 ? clean.substring(0, 80) : clean;
        }
        return "";
    }
}
