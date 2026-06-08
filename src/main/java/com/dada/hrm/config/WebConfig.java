package com.dada.hrm.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    // This class tells Spring MVC which URLs must pass through AuthInterceptor.
    private final AuthInterceptor authInterceptor;

    public WebConfig(AuthInterceptor authInterceptor) {
        this.authInterceptor = authInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // Protect dashboard and all /api/** URLs.
        // Login/logout must stay open, otherwise nobody could sign in.
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/dashboard", "/api/**")
                .excludePathPatterns("/api/auth/login", "/api/auth/logout");
    }
}
