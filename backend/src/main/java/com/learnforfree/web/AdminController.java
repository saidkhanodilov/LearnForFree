package com.learnforfree.web;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.learnforfree.security.CurrentUser;
import com.learnforfree.service.AdminService;
import com.learnforfree.service.AdminViews;
import com.learnforfree.service.AnnouncementService;
import com.learnforfree.service.Views;

/**
 * Admin-only API: the site overview, the learner list and role changes, and announcements.
 * SecurityConfig allows only ROLE_ADMIN here. Course editing lives in ManageController, which teachers may use too.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService admin;
    private final AnnouncementService announcements;

    public AdminController(AdminService admin, AnnouncementService announcements) {
        this.admin = admin;
        this.announcements = announcements;
    }

    @GetMapping("/overview")
    public AdminViews.Overview overview() {
        return admin.overview();
    }

    /** One page of learners. Pages are capped at 100 so one request can never pull the whole table. */
    @GetMapping("/users")
    public AdminViews.UserPage users(@RequestParam(defaultValue = "") String q,
                                     @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "25") int size) {
        return admin.users(q, Math.max(page, 0), Math.min(Math.max(size, 1), 100));
    }

    @PutMapping("/users/{id}/role")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setRole(@PathVariable UUID id, @Valid @RequestBody AdminViews.RoleRequest req, Authentication auth) {
        admin.setRole(id, req.role(), CurrentUser.from(auth).id());
    }

    @GetMapping("/announcements")
    public List<Views.AnnouncementView> announcementHistory(Authentication auth) {
        return announcements.history(CurrentUser.from(auth));
    }

    @PostMapping("/announcements")
    @ResponseStatus(HttpStatus.CREATED)
    public Views.AnnouncementView publish(@Valid @RequestBody AdminViews.AnnouncementRequest req, Authentication auth) {
        return announcements.publish(req, CurrentUser.from(auth));
    }
}
