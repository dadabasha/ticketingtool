package com.dada.hrm.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import jakarta.servlet.http.HttpSession;

@Controller
public class PageController {
    // This controller returns HTML pages from src/main/resources/templates.
    // It does not return JSON like @RestController does.

    @GetMapping({ "/", "/login" })
    public String login() {
        // Spring looks for templates/login.html because we return "login".
        return "login";
    }

    @GetMapping("/dashboard")
    public String dashboard(HttpSession session) {
        // Spring looks for templates/dashboard.html because we return "dashboard".
        // Security check:
        // Do not show the dashboard HTML shell to a user who has no valid login
        // session. The JSON APIs are also protected, but this redirect avoids
        // exposing the application screen before authentication.
        if (session.getAttribute("userId") == null) {
            return "redirect:/login";
        }
        return "dashboard";
    }
}
