package com.learnforfree.config;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "lff")
public record AppProperties(Supabase supabase, String adminEmails, Native nativeTool) {

    public record Supabase(String url, String publishableKey, String secretKey, String jwtSecret,
                           String storageBucket) {

        /** Project URL without a trailing slash, e.g. https://abcd.supabase.co */
        public String baseUrl() {
            return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
        }

        public String issuer() {
            return baseUrl() + "/auth/v1";
        }
    }

    public record Native(String inspectorPath) {
    }

    /** Emails that are promoted to admin automatically when they sign in. */
    public Set<String> adminEmailSet() {
        if (adminEmails == null || adminEmails.isBlank()) return Set.of();
        return Arrays.stream(adminEmails.split(","))
                .map(e -> e.trim().toLowerCase(Locale.ROOT))
                .filter(e -> !e.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }
}
