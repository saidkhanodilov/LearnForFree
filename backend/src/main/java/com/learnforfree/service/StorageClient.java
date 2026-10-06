package com.learnforfree.service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Collection;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.learnforfree.config.AppProperties;

import tools.jackson.databind.ObjectMapper;

/**
 * Minimal client for the Supabase Storage REST API. Uses the secret key, so
 * it only ever runs on the server. The bucket is private: learners get
 * short-lived signed URLs, never direct access.
 */
@Service
public class StorageClient {

    private static final Logger log = LoggerFactory.getLogger(StorageClient.class);

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    private final AppProperties.Supabase supabase;
    private final ObjectMapper json;

    public StorageClient(AppProperties props, ObjectMapper json) {
        this.supabase = props.supabase();
        this.json = json;
    }

    /** Creates the private media bucket on first start if it does not exist yet. */
    @EventListener(ApplicationReadyEvent.class)
    public void ensureBucket() {
        try {
            HttpResponse<String> get = send(request("/bucket/" + supabase.storageBucket()).GET());
            if (get.statusCode() == 200) return;
            String body = json.writeValueAsString(Map.of(
                    "id", supabase.storageBucket(), "name", supabase.storageBucket(), "public", false));
            HttpResponse<String> created = send(request("/bucket")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body)));
            if (created.statusCode() / 100 == 2) {
                log.info("Created private storage bucket '{}'", supabase.storageBucket());
            } else {
                log.warn("Could not create storage bucket: HTTP {} {}", created.statusCode(), created.body());
            }
        } catch (IOException e) {
            log.warn("Supabase Storage is unreachable: {}", e.getMessage());
        }
    }

    public void upload(String path, Path file, String contentType) {
        try {
            HttpResponse<String> res = send(request("/object/" + supabase.storageBucket() + "/" + encodePath(path))
                    .timeout(Duration.ofMinutes(30))
                    .header("Content-Type", contentType)
                    .header("x-upsert", "false")
                    .header("cache-control", "3600")
                    .POST(HttpRequest.BodyPublishers.ofFile(file)));
            if (res.statusCode() / 100 != 2) {
                log.warn("Storage upload failed: HTTP {} {}", res.statusCode(), res.body());
                String hint = res.statusCode() == 413 || res.body().contains("maximum allowed size")
                        ? "File is larger than your Supabase storage limit (50 MB on the free plan)."
                        : "Storage rejected the upload.";
                throw new ApiException(HttpStatus.BAD_GATEWAY, hint);
            }
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not reach storage");
        }
    }

    /** A time-limited URL for a private object. With {@code downloadAs}, browsers save instead of open. */
    public String signedUrl(String path, Duration ttl, String downloadAs) {
        try {
            String body = json.writeValueAsString(Map.of("expiresIn", ttl.toSeconds()));
            HttpResponse<String> res = send(request("/object/sign/" + supabase.storageBucket() + "/" + encodePath(path))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body)));
            if (res.statusCode() != 200) {
                log.warn("Signing failed: HTTP {} {}", res.statusCode(), res.body());
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not prepare the file");
            }
            String signed = json.readTree(res.body()).get("signedURL").asString();
            String url = supabase.baseUrl() + "/storage/v1" + signed;
            if (downloadAs != null) {
                url += "&download=" + URLEncoder.encode(downloadAs, StandardCharsets.UTF_8);
            }
            return url;
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not reach storage");
        }
    }

    /** Best-effort delete; a leftover object is harmless, so failures are only logged. */
    public void delete(Collection<String> paths) {
        if (paths.isEmpty()) return;
        try {
            String body = json.writeValueAsString(Map.of("prefixes", paths));
            HttpResponse<String> res = send(request("/object/" + supabase.storageBucket())
                    .header("Content-Type", "application/json")
                    .method("DELETE", HttpRequest.BodyPublishers.ofString(body)));
            if (res.statusCode() / 100 != 2) log.warn("Storage delete failed: HTTP {}", res.statusCode());
        } catch (IOException e) {
            log.warn("Storage delete failed: {}", e.getMessage());
        }
    }

    private HttpRequest.Builder request(String apiPath) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(supabase.baseUrl() + "/storage/v1" + apiPath))
                .timeout(Duration.ofSeconds(30))
                .header("apikey", supabase.secretKey());
        // Legacy service_role keys are JWTs and also go in Authorization;
        // new sb_secret_ keys are accepted through the apikey header alone.
        if (supabase.secretKey().startsWith("eyJ")) {
            b.header("Authorization", "Bearer " + supabase.secretKey());
        }
        return b;
    }

    private HttpResponse<String> send(HttpRequest.Builder b) throws IOException {
        try {
            return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", e);
        }
    }

    private static String encodePath(String path) {
        StringBuilder out = new StringBuilder();
        for (String part : path.split("/")) {
            if (!out.isEmpty()) out.append('/');
            out.append(URLEncoder.encode(part, StandardCharsets.UTF_8).replace("+", "%20"));
        }
        return out.toString();
    }
}
