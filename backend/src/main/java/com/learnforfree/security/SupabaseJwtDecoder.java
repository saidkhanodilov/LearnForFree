package com.learnforfree.security;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.util.List;

import javax.crypto.spec.SecretKeySpec;

import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import com.learnforfree.config.AppProperties;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jwt.JWTParser;

/**
 * Verifies Supabase Auth access tokens.
 *
 * <p>Current Supabase projects sign tokens with asymmetric keys (ES256/RS256)
 * published at {@code /auth/v1/.well-known/jwks.json}; older projects use a
 * shared HS256 secret. Both are supported; HS256 is only accepted when the
 * secret is configured. Every token must also come from our project
 * (issuer), be meant for logged-in users (audience + role) and not be expired.
 */
public class SupabaseJwtDecoder implements JwtDecoder {

    private final JwtDecoder jwks;
    private final JwtDecoder hmac;

    public SupabaseJwtDecoder(AppProperties.Supabase supabase) {
        OAuth2TokenValidator<Jwt> validator = new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(supabase.issuer()),
                SupabaseJwtDecoder::requireAuthenticatedUser);

        NimbusJwtDecoder asymmetric = NimbusJwtDecoder
                .withJwkSetUri(supabase.issuer() + "/.well-known/jwks.json")
                .jwsAlgorithms(algs -> {
                    algs.add(SignatureAlgorithm.ES256);
                    algs.add(SignatureAlgorithm.RS256);
                })
                .build();
        asymmetric.setJwtValidator(validator);
        this.jwks = asymmetric;

        String secret = supabase.jwtSecret();
        if (secret != null && !secret.isBlank()) {
            NimbusJwtDecoder symmetric = NimbusJwtDecoder
                    .withSecretKey(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"))
                    .macAlgorithm(MacAlgorithm.HS256)
                    .build();
            symmetric.setJwtValidator(validator);
            this.hmac = symmetric;
        } else {
            this.hmac = null;
        }
    }

    @Override
    public Jwt decode(String token) throws JwtException {
        JWSAlgorithm alg;
        try {
            alg = (JWSAlgorithm) JWTParser.parse(token).getHeader().getAlgorithm();
        } catch (ParseException | ClassCastException e) {
            throw new BadJwtException("Malformed token");
        }
        if (JWSAlgorithm.HS256.equals(alg)) {
            if (hmac == null) throw new BadJwtException("HS256 tokens are not accepted");
            return hmac.decode(token);
        }
        return jwks.decode(token);
    }

    /** Rejects anonymous/service tokens: only real signed-in users may call the API. */
    private static OAuth2TokenValidatorResult requireAuthenticatedUser(Jwt jwt) {
        boolean ok = jwt.getSubject() != null
                && "authenticated".equals(jwt.getClaimAsString("role"))
                && jwt.getAudience() != null
                && List.copyOf(jwt.getAudience()).contains("authenticated");
        return ok ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Not a user token", null));
    }
}
