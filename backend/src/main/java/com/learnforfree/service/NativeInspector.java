package com.learnforfree.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.learnforfree.config.AppProperties;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Bridge to the C++ {@code lff-inspect} tool (see /native). It identifies an
 * uploaded file from its real bytes and reads video durations. Uploads fail
 * closed: if the tool is missing or misbehaves, nothing gets stored.
 */
@Service
public class NativeInspector {

    private static final Logger log = LoggerFactory.getLogger(NativeInspector.class);
    private static final long TIMEOUT_SECONDS = 20;

    public record Result(String type, String mime, String category, long sizeBytes, Double durationSeconds) {
    }

    private final Path executable;
    private final ObjectMapper json;

    public NativeInspector(AppProperties props, ObjectMapper json) {
        this.executable = Path.of(props.nativeTool().inspectorPath()).toAbsolutePath().normalize();
        this.json = json;
        if (!Files.isExecutable(executable)) {
            log.warn("C++ inspector not found at {} - uploads are disabled until it is built "
                    + "(run: ./gradlew buildNative)", executable);
        }
    }

    public boolean available() {
        return Files.isExecutable(executable);
    }

    public Result inspect(Path file) {
        if (!available()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "File inspector is not installed on the server. Run ./gradlew buildNative.");
        }
        try {
            Process process = new ProcessBuilder(executable.toString(), file.toAbsolutePath().toString())
                    .redirectErrorStream(true)
                    .start();
            String output;
            try (InputStream out = process.getInputStream()) {
                output = new String(out.readNBytes(4096), StandardCharsets.UTF_8).strip();
            }
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IOException("inspector timed out");
            }
            if (process.exitValue() != 0) throw new IOException("inspector failed: " + output);

            JsonNode node = json.readTree(output);
            JsonNode duration = node.get("durationSeconds");
            return new Result(
                    node.get("type").asString(),
                    node.get("mime").asString(),
                    node.get("category").asString(),
                    node.get("sizeBytes").asLong(),
                    duration == null || duration.isNull() ? null : duration.asDouble());
        } catch (IOException e) {
            log.error("File inspection failed", e);
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not inspect the uploaded file");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Upload interrupted");
        }
    }
}
