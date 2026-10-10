package com.learnforfree.security;

import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * The caller of a request. {@code id} is null for visitors who are not signed in.
 * The flags come from the authorities that ProfileAuthenticationConverter attached, which were read from our
 * profiles table on this request.
 */
public record CurrentUser(UUID id, boolean admin, boolean teacher) {

    /** Convenience for a learner or admin without the teacher flag (used by tests and older call sites). */
    public CurrentUser(UUID id, boolean admin) {
        this(id, admin, false);
    }

    public static CurrentUser from(Authentication auth) {
        if (!(auth instanceof JwtAuthenticationToken token)) return new CurrentUser(null, false, false);
        boolean admin = hasAuthority(token, "ROLE_ADMIN");
        boolean teacher = hasAuthority(token, "ROLE_TEACHER");
        return new CurrentUser(UUID.fromString(token.getToken().getSubject()), admin, teacher);
    }

    private static boolean hasAuthority(JwtAuthenticationToken token, String name) {
        return token.getAuthorities().stream().anyMatch(a -> name.equals(a.getAuthority()));
    }

    public boolean signedIn() {
        return id != null;
    }

    /** Admins and teachers may create and edit course content. Teachers are limited to courses they own. */
    public boolean manager() {
        return admin || teacher;
    }
}
