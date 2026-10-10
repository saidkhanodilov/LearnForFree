package com.learnforfree.security;

import java.util.List;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import com.learnforfree.domain.Profile;
import com.learnforfree.service.ProfileService;

/**
 * Turns a verified Supabase token into a Spring Security principal. The role
 * comes from our own profiles table, never from token claims a user could
 * influence (such as user_metadata).
 */
@Component
public class ProfileAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final ProfileService profiles;

    public ProfileAuthenticationConverter(ProfileService profiles) {
        this.profiles = profiles;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Profile profile = profiles.syncFromToken(jwt);
        String authority = profile.isAdmin() ? "ROLE_ADMIN" : profile.isTeacher() ? "ROLE_TEACHER" : "ROLE_STUDENT";
        return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority(authority)), jwt.getSubject());
    }
}
