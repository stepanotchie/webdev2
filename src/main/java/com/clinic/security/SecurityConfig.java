package com.clinic.security;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Week 15 (F3). Everything about WHO may call WHAT is decided here, on the server.
 * The browser UI hides buttons for convenience, but this class is the real lock.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity // turns on @PreAuthorize in the service layer (second line of defence)
public class SecurityConfig {

    /** BCrypt = adaptive, salted, one-way. Cost 12 means 2^12 rounds: slow enough to hurt a password cracker. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, SecurityResponseHandlers handlers) throws Exception {
        http
            // CORS must be decided INSIDE the security chain, before authentication (a preflight carries no cookie).
            .cors(Customizer.withDefaults())

            // CSRF stays ON. Default = token stored in the server session (HttpSessionCsrfTokenRepository);
            // every POST/PUT/PATCH/DELETE (also login and logout) must send it in the X-CSRF-TOKEN header.
            // The browser gets the token from GET /api/auth/csrf (AuthController).

            // Session login only. No HTTP Basic popup, no default generated login page.
            .httpBasic(basic -> basic.disable())

            // Do not remember rejected requests: I never redirect, so there is nothing to replay after login.
            .requestCache(cache -> cache.disable())

            // The login form is my own page (index.html). Spring only needs the URL that receives the POST.
            .formLogin(form -> form
                .loginPage("/index.html")
                .loginProcessingUrl("/api/auth/login")
                .successHandler(handlers::loginSuccess)
                .failureHandler(handlers::loginFailure))

            .logout(logout -> logout
                .logoutUrl("/api/auth/logout")                 // POST + CSRF token
                .logoutSuccessHandler(handlers::logoutSuccess)
                .invalidateHttpSession(true)                   // the server forgets the session
                .clearAuthentication(true)
                .deleteCookies("JSESSIONID"))                  // and the browser drops the cookie

            // JSON 401 / 403 instead of redirects to an HTML page.
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(handlers::unauthorized)
                .accessDeniedHandler(handlers::forbidden))

            // The permission matrix (documented in docs/week15/lecture.md). The FIRST matching rule wins.
            .authorizeHttpRequests(auth -> auth
                // public: the page shell and its assets. They contain no clinic data.
                .requestMatchers("/", "/index.html", "/favicon.ico", "/css/**", "/js/**").permitAll()
                .requestMatchers("/error").permitAll()
                .requestMatchers("/actuator/health").permitAll()
                // public: the safe bootstrap for the login flow (a token only, no data)
                .requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                // reads: both roles (list, detail, history, report data, current user)
                .requestMatchers(HttpMethod.GET, "/api/**").hasAnyRole("READER", "MANAGER")
                // every other method on /api (POST, PUT, PATCH, DELETE): MANAGER only
                .requestMatchers("/api/**").hasRole("MANAGER")
                // anything I did not think of is closed, not open
                .anyRequest().denyAll());

        return http.build();
    }

    /**
     * CORS is a BROWSER rule for cross-origin pages. It is not authentication. Same-origin (the default setup)
     * needs none of it. For a page on another origin (e.g. Live Server on :5500) I list that exact origin:
     * a wildcard "*" is not allowed together with credentials.
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origins}") String[] allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.asList(allowedOrigins));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Content-Type", "Accept", "X-CSRF-TOKEN"));
        config.setAllowCredentials(true); // needed so the browser sends the session cookie cross-origin
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
