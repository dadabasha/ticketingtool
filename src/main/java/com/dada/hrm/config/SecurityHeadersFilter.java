package com.dada.hrm.config;

import java.io.IOException;
import java.util.Set;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class SecurityHeadersFilter extends OncePerRequestFilter {
    private static final Set<String> STATE_CHANGING_METHODS = Set.of(
            HttpMethod.POST.name(),
            HttpMethod.PUT.name(),
            HttpMethod.PATCH.name(),
            HttpMethod.DELETE.name());

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        addSecurityHeaders(response);

        if (isStateChangingApiRequest(request) && isCrossSiteRequest(request)) {
            response.sendError(HttpStatus.FORBIDDEN.value(), "Cross-site request blocked");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private void addSecurityHeaders(HttpServletResponse response) {
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
        response.setHeader("Permissions-Policy", "camera=(), microphone=(), geolocation=()");
        response.setHeader("Content-Security-Policy",
                "default-src 'self'; "
                        + "script-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net; "
                        + "style-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net; "
                        + "img-src 'self' data:; "
                        + "font-src 'self' https://cdn.jsdelivr.net data:; "
                        + "connect-src 'self'; "
                        + "frame-ancestors 'none'; "
                        + "base-uri 'self'; "
                        + "form-action 'self'");
    }

    private boolean isStateChangingApiRequest(HttpServletRequest request) {
        return request.getRequestURI().startsWith("/api/")
                && STATE_CHANGING_METHODS.contains(request.getMethod());
    }

    private boolean isCrossSiteRequest(HttpServletRequest request) {
        String origin = request.getHeader("Origin");
        if (origin != null && !origin.isBlank()) {
            return !isSameOrigin(origin, request);
        }
        String referer = request.getHeader("Referer");
        return referer != null && !referer.isBlank() && !isSameOrigin(referer, request);
    }

    private boolean isSameOrigin(String candidate, HttpServletRequest request) {
        String expected = request.getScheme() + "://" + request.getServerName();
        if (request.getServerPort() != 80 && request.getServerPort() != 443) {
            expected += ":" + request.getServerPort();
        }
        return candidate.startsWith(expected + "/") || candidate.equals(expected);
    }
}
