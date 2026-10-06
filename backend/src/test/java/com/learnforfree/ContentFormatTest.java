package com.learnforfree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.learnforfree.service.ApiException;
import com.learnforfree.service.ContentFormat;

class ContentFormatTest {

    @Test
    void markdownNeverRendersRawHtmlOrScriptLinks() {
        String html = ContentFormat.markdownToHtml("""
                # Hello
                <script>alert(1)</script>
                [click](javascript:alert(1)) and **bold**
                """);
        assertThat(html).contains("<h1>Hello</h1>", "<strong>bold</strong>", "&lt;script&gt;");
        assertThat(html).doesNotContain("<script>", "javascript:");
    }

    @Test
    void markdownSupportsTables() {
        assertThat(ContentFormat.markdownToHtml("| a | b |\n|---|---|\n| 1 | 2 |")).contains("<table>");
    }

    @Test
    void slugify() {
        assertThat(ContentFormat.slugify("Core Java")).isEqualTo("core-java");
        assertThat(ContentFormat.slugify("  Spring Boot + Kafka!! ")).isEqualTo("spring-boot-kafka");
        assertThat(ContentFormat.slugify("C++ for Beginners")).isEqualTo("cpp-for-beginners");
        assertThat(ContentFormat.slugify("Über Café")).isEqualTo("uber-cafe");
        assertThat(ContentFormat.slugify("!!!")).isEqualTo("skill");
    }

    @Test
    void videoLinksBecomePrivacyFriendlyEmbeds() {
        assertThat(ContentFormat.toEmbedUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=1m30s"))
                .isEqualTo("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ?start=90");
        assertThat(ContentFormat.toEmbedUrl("https://youtu.be/dQw4w9WgXcQ"))
                .isEqualTo("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ");
        assertThat(ContentFormat.toEmbedUrl("https://vimeo.com/76979871"))
                .isEqualTo("https://player.vimeo.com/video/76979871");
        assertThat(ContentFormat.toEmbedUrl("  ")).isNull();
    }

    @Test
    void foreignVideoHostsAreRejected() {
        assertThatThrownBy(() -> ContentFormat.toEmbedUrl("https://evil.example/watch?v=abcdefgh"))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> ContentFormat.toEmbedUrl("https://youtube.com/watch?v=\"><script>"))
                .isInstanceOf(ApiException.class);
    }
}
