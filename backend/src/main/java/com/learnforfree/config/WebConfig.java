package com.learnforfree.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Clean page URLs: /login serves static/login.html, and so on. */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private static final String[] PAGES = {
        "about", "login", "signup", "forgot-password", "reset-password",
        "dashboard", "skill", "lesson", "quiz", "admin", "account"
    };

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        for (String page : PAGES) {
            registry.addViewController("/" + page).setViewName("forward:/" + page + ".html");
        }
    }
}
