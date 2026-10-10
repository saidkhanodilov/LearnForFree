package com.learnforfree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.learnforfree.config.AppProperties;
import com.learnforfree.service.ApiException;
import com.learnforfree.service.FilePolicy;
import com.learnforfree.service.NativeInspector;

import tools.jackson.databind.json.JsonMapper;

/** Runs the real C++ binary (built by the buildNative task) from Java. */
class NativeInspectorTest {

    @TempDir
    Path dir;

    NativeInspector inspector;

    @BeforeEach
    void setUp() {
        String path = System.getProperty("lff.native.inspector-path", "../native/build/lff-inspect");
        inspector = new NativeInspector(new AppProperties(null, "", new AppProperties.Native(path), null),
                JsonMapper.builder().build());
        assumeTrue(inspector.available(), "C++ inspector not built");
    }

    @Test
    void detectsPdfByContent() throws IOException {
        Path f = write("notes.pdf", "%PDF-1.7\n1 0 obj\n".getBytes(StandardCharsets.US_ASCII));
        NativeInspector.Result r = inspector.inspect(f);
        assertThat(r.type()).isEqualTo("pdf");
        FilePolicy.checkResource(r, "notes.pdf");
    }

    @Test
    void renamedExecutableIsRejected() throws IOException {
        Path f = write("slides.pdf", new byte[] {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0});
        NativeInspector.Result r = inspector.inspect(f);
        assertThat(r.category()).isEqualTo("executable");
        assertThatThrownBy(() -> FilePolicy.checkResource(r, "slides.pdf")).isInstanceOf(ApiException.class);
    }

    @Test
    void extensionMustMatchContent() throws IOException {
        Path f = write("photo.png", "%PDF-1.4".getBytes(StandardCharsets.US_ASCII));
        NativeInspector.Result r = inspector.inspect(f);
        assertThatThrownBy(() -> FilePolicy.checkResource(r, "photo.png"))
                .hasMessageContaining("does not match");
    }

    @Test
    void htmlUploadedAsTextIsServedAsPlainText() throws IOException {
        Path f = write("Main.java", "public class Main {}\n".getBytes(StandardCharsets.UTF_8));
        NativeInspector.Result r = inspector.inspect(f);
        FilePolicy.checkResource(r, "Main.java");
        assertThat(FilePolicy.storedMime(r)).startsWith("text/plain");
    }

    @Test
    void readsMp4Duration() throws IOException {
        ByteArrayOutputStream mp4 = new ByteArrayOutputStream();
        mp4.writeBytes(box("ftyp", concat("isom".getBytes(), new byte[] {0, 0, 2, 0}, "isomiso2mp41".getBytes())));
        ByteBuffer mvhd = ByteBuffer.allocate(100);
        mvhd.putInt(0).putInt(0).putInt(0).putInt(600).putInt(600 * 125); // v0, times, timescale, duration
        mp4.writeBytes(box("moov", box("mvhd", mvhd.array())));
        Path f = write("intro.mp4", mp4.toByteArray());

        NativeInspector.Result r = inspector.inspect(f);
        assertThat(r.type()).isEqualTo("mp4");
        assertThat(r.durationSeconds()).isEqualTo(125.0);
        FilePolicy.checkVideo(r, "intro.mp4");
    }

    @Test
    void safeFileNames() {
        assertThat(FilePolicy.safeFileName("../../etc/passwd")).isEqualTo("passwd");
        assertThat(FilePolicy.safeFileName("C:\\Users\\me\\My Notes (1).pdf")).isEqualTo("My_Notes_1_.pdf");
        assertThat(FilePolicy.safeFileName(".env")).isEqualTo("env");
    }

    private Path write(String name, byte[] content) throws IOException {
        return Files.write(dir.resolve(name), content);
    }

    private static byte[] box(String type, byte[] payload) {
        return ByteBuffer.allocate(8 + payload.length).putInt(8 + payload.length)
                .put(type.getBytes(StandardCharsets.US_ASCII)).put(payload).array();
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) out.writeBytes(p);
        return out.toByteArray();
    }
}
