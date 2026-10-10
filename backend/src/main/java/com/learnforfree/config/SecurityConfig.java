package com.learnforfree.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;

import com.learnforfree.security.ProfileAuthenticationConverter;
import com.learnforfree.security.SupabaseJwtDecoder;

@Configuration
public class SecurityConfig {

    @Bean
    JwtDecoder jwtDecoder(AppProperties props) {
        return new SupabaseJwtDecoder(props.supabase());
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtDecoder decoder,
                                            ProfileAuthenticationConverter converter,
                                            AppProperties props) throws Exception {
        String supabase = props.supabase().baseUrl();
        String csp = String.join("; ",
                "default-src 'self'",
                "script-src 'self'",
                "style-src 'self'",
                "font-src 'self'",
                "img-src 'self' data: " + supabase,
                "media-src 'self' blob: " + supabase,
                "connect-src 'self' " + supabase,
                "frame-src https://www.youtube-nocookie.com https://player.vimeo.com",
                "frame-ancestors 'none'",
                "object-src 'none'",
                "base-uri 'self'",
                "form-action 'self'");

        http
            // The API is stateless and authenticated with bearer tokens sent by
            // JavaScript, never with cookies, so CSRF attacks do not apply.
            .csrf(csrf -> csrf.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                // Course authoring: admins, and teachers for their own courses (enforced in ContentManager).
                .requestMatchers("/api/manage/**").hasAnyRole("ADMIN", "TEACHER")
                .requestMatchers(HttpMethod.GET, "/api/config", "/api/skills", "/api/skills/*",
                        "/api/paths", "/api/paths/*").permitAll()
                .requestMatchers("/api/**").authenticated()
                .anyRequest().permitAll())
            .oauth2ResourceServer(rs -> rs.jwt(jwt -> jwt.decoder(decoder).jwtAuthenticationConverter(converter)))
            .headers(h -> h
                // Security's default "no-store" would stop browsers caching the static site. WebConfig
                // sets no-store on API responses instead, where it belongs.
                .cacheControl(c -> c.disable())
                .contentSecurityPolicy(c -> c.policyDirectives(csp))
                .referrerPolicy(r -> r.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                .frameOptions(f -> f.deny())
                .permissionsPolicyHeader(p -> p.policy("camera=(), microphone=(), geolocation=(), payment=()")));
        return http.build();
    }
}
