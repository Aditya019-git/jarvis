package com.jarvis.config;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Forwards React Router client-side paths to /index.html when the built frontend
 * is served directly by Spring Boot in standalone desktop/local app mode.
 */
@Controller
public class SpaForwardController {

    @GetMapping({
            "/auth",
            "/profile-data",
            "/profiles",
            "/resume-builder",
            "/documents",
            "/jobs",
            "/apply",
            "/applications",
            "/applications/{id:[^\\.]*}",
            "/admin"
    })
    public String forwardSpaRoutes() {
        return "forward:/index.html";
    }
}
