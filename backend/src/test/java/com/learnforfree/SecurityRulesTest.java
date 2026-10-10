package com.learnforfree;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.learnforfree.config.AppProperties;
import com.learnforfree.config.SecurityConfig;
import com.learnforfree.security.ProfileAuthenticationConverter;
import com.learnforfree.service.AdminService;
import com.learnforfree.service.AdminViews;
import com.learnforfree.service.AnnouncementService;
import com.learnforfree.service.ClassReport;
import com.learnforfree.service.ContentManager;
import com.learnforfree.service.ObjectiveService;
import com.learnforfree.service.PathService;
import com.learnforfree.service.CatalogService;
import com.learnforfree.service.ProfileService;
import com.learnforfree.service.ProgressService;
import com.learnforfree.service.QuizService;
import com.learnforfree.service.ReminderService;
import com.learnforfree.web.AdminController;
import com.learnforfree.web.ManageController;
import com.learnforfree.web.PublicController;

@WebMvcTest(controllers = {PublicController.class, AdminController.class, ManageController.class}, properties = {
        "lff.supabase.url=https://example.supabase.co",
        "lff.supabase.publishable-key=sb_publishable_test",
        "lff.supabase.secret-key=sb_secret_test",
        // Keep this test independent of any real push keys in the local .env file.
        "lff.push.vapid-public-key=",
        "lff.push.vapid-private-key=",
        "lff.push.subject=",
        "lff.admin-emails=",
        "lff.native-tool.inspector-path=missing"})
class SecurityRulesTest {

    @TestConfiguration
    @EnableConfigurationProperties(AppProperties.class)
    @Import(SecurityConfig.class)
    static class Config {
    }

    @Autowired
    MockMvc mvc;

    @MockitoBean CatalogService catalog;
    @MockitoBean ProgressService progress;
    @MockitoBean ProfileService profiles;
    @MockitoBean AdminService admin;
    @MockitoBean QuizService quizzes;
    @MockitoBean ReminderService reminders;
    @MockitoBean PathService paths;
    @MockitoBean AnnouncementService announcements;
    @MockitoBean ContentManager content;
    @MockitoBean ObjectiveService objectives;
    @MockitoBean ClassReport report;
    @MockitoBean ProfileAuthenticationConverter converter;

    private static final String USER = UUID.randomUUID().toString();

    @Test
    void visitorsCanBrowseTheCatalogue() throws Exception {
        when(catalog.listSkills(any())).thenReturn(List.of());
        mvc.perform(get("/api/skills")).andExpect(status().isOk());
        mvc.perform(get("/api/config")).andExpect(status().isOk());
    }

    @Test
    void lessonsAndDashboardRequireSignIn() throws Exception {
        mvc.perform(get("/api/me/dashboard")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/lessons/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/units/" + UUID.randomUUID() + "/quiz")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/units/" + UUID.randomUUID() + "/quiz/attempts")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answers\":{}}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void studentsCannotReachAdminApi() throws Exception {
        mvc.perform(get("/api/admin/overview")
                        .with(jwt().jwt(j -> j.subject(USER)).authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/manage/skills").contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"x\"}")
                        .with(jwt().jwt(j -> j.subject(USER)).authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminsCanReachAdminApi() throws Exception {
        when(admin.overview()).thenReturn(new AdminViews.Overview(1, 1, 0, 0, 0, 0, 0, 0, 0, List.of(), true, 0, 0));
        mvc.perform(get("/api/admin/overview")
                        .with(jwt().jwt(j -> j.subject(USER)).authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());
    }

    @Test
    void invalidInputIsRejected() throws Exception {
        mvc.perform(post("/api/manage/skills").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\",\"accent\":\"red\"}")
                        .with(jwt().jwt(j -> j.subject(USER)).authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void securityHeadersAreSent() throws Exception {
        when(catalog.listSkills(any())).thenReturn(List.of());
        mvc.perform(get("/api/skills"))
                .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.containsString("script-src 'self'")))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void apiResponsesAreNeverStored() throws Exception {
        when(catalog.listSkills(any())).thenReturn(List.of());
        mvc.perform(get("/api/skills"))
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    @Test
    void staticFilesAreKeptButRevalidated() throws Exception {
        // Not "no-store": browsers keep the file and only re-check it, so deploys take effect at once.
        mvc.perform(get("/css/app.css"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-cache"));
    }

    @Test
    void fontsAndStylesAreOnlyLoadedFromOwnSite() throws Exception {
        // The site is self-hosted, so no third-party host may receive visitors' requests.
        when(catalog.listSkills(any())).thenReturn(List.of());
        mvc.perform(get("/api/skills"))
                .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.containsString("font-src 'self';")))
                .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.containsString("style-src 'self';")))
                .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("googleapis"))));
    }

    @Test
    void reminderTimesAreClockHoursAndSavedForTheLearner() throws Exception {
        mvc.perform(put("/api/me/reminders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"hour\":25,\"timeZone\":\"UTC\"}")
                        .with(jwt().jwt(j -> j.subject(USER))))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/me/reminders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"hour\":19,\"timeZone\":\"Asia/Tashkent\"}")
                        .with(jwt().jwt(j -> j.subject(USER))))
                .andExpect(status().isNoContent());
        verify(reminders).savePreferences(UUID.fromString(USER), true, 19, "Asia/Tashkent");
    }

    @Test
    void configPublishesNoPushKeyWhenRemindersAreOff() throws Exception {
        mvc.perform(get("/api/config"))
                .andExpect(jsonPath("$.supabaseKey").value("sb_publishable_test"))
                .andExpect(jsonPath("$.vapidPublicKey").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void teachersCannotReachTheAdminArea() throws Exception {
        mvc.perform(get("/api/admin/overview")
                        .with(jwt().jwt(j -> j.subject(USER)).authorities(new SimpleGrantedAuthority("ROLE_TEACHER"))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/users")
                        .with(jwt().jwt(j -> j.subject(USER)).authorities(new SimpleGrantedAuthority("ROLE_TEACHER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void learnersCannotReachTheAuthoringArea() throws Exception {
        mvc.perform(get("/api/manage/skills")
                        .with(jwt().jwt(j -> j.subject(USER)).authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/manage/overview")
                        .with(jwt().jwt(j -> j.subject(USER)).authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void teachersReachAuthoringButNotAdminOnlyActions() throws Exception {
        when(content.listCourses(any())).thenReturn(List.of());
        mvc.perform(get("/api/manage/skills")
                        .with(jwt().jwt(j -> j.subject(USER)).authorities(new SimpleGrantedAuthority("ROLE_TEACHER"))))
                .andExpect(status().isOk());
        // Reordering the shared course list is admin-only, enforced in ContentManager; the endpoint itself is open to managers.
        mvc.perform(get("/api/admin/announcements")
                        .with(jwt().jwt(j -> j.subject(USER)).authorities(new SimpleGrantedAuthority("ROLE_TEACHER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousVisitorsCannotUseAuthoringButCanBrowsePaths() throws Exception {
        mvc.perform(get("/api/manage/skills")).andExpect(status().isUnauthorized());
        when(paths.listPublished(any())).thenReturn(List.of());
        mvc.perform(get("/api/paths")).andExpect(status().isOk());
    }
}
