package com.learnforfree.security;

import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** The caller of a request; {@code id} is null for visitors who are not signed in. */
public record CurrentUser(UUID id, boolean admin) {

    public static CurrentUser from(Authentication auth) {
        if (!(auth instanceof JwtAuthenticationToken token)) return new CurrentUser(null, false);
        boolean admin = token.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        return new CurrentUser(UUID.fromString(token.getToken().getSubject()), admin);
    }

    public boolean signedIn() {
        return id != null;
    }
}
