package com.clinic.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.stereotype.Component;

/**
 * Every security answer is JSON in the same shape as my ErrorResponse { status, message, timestamp, errors }.
 * Without this, Spring Security would REDIRECT an anonymous fetch() to an HTML login page, and my JavaScript
 * would then fail with "Unexpected token <". An API must answer 401 or 403, never a redirect.
 */
@Component
public class SecurityResponseHandlers {

    private static final Logger log = LoggerFactory.getLogger(SecurityResponseHandlers.class);

    /** 401: no valid login. Used by the filter chain for anonymous requests to protected URLs. */
    public void unauthorized(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException ex) throws IOException {
        log.warn("category=UNAUTHENTICATED op=\"{}\"", MDC.get(ApiRequestIdFilter.MDC_OPERATION));
        writeError(response, 401, "Authentication required. Please sign in.");
    }

    /** 403: logged in but not allowed, OR the CSRF token is missing/invalid. The message tells them apart. */
    public void forbidden(HttpServletRequest request, HttpServletResponse response,
            AccessDeniedException ex) throws IOException {
        if (ex instanceof CsrfException) {
            log.warn("category=CSRF_REJECTED op=\"{}\"", MDC.get(ApiRequestIdFilter.MDC_OPERATION));
            writeError(response, 403, "Security token missing or expired. Please try again.");
        } else {
            log.warn("category=ACCESS_DENIED op=\"{}\"", MDC.get(ApiRequestIdFilter.MDC_OPERATION));
            writeError(response, 403, "You do not have permission to do this.");
        }
    }

    /** 200 + the safe current-user JSON after a successful login. */
    public void loginSuccess(HttpServletRequest request, HttpServletResponse response,
            Authentication authentication) throws IOException {
        CurrentUser user = CurrentUser.from(authentication);
        response.setStatus(200);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"username\":\"" + escape(user.username()) + "\",\"role\":\""
                + escape(user.role()) + "\"}");
    }

    /**
     * 401 for a wrong password, an unknown user and a disabled account alike. The same message for all of them,
     * so an attacker cannot learn which usernames exist.
     */
    public void loginFailure(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException ex) throws IOException {
        log.warn("category=LOGIN_FAILURE op=\"{}\"", MDC.get(ApiRequestIdFilter.MDC_OPERATION));
        writeError(response, 401, "Invalid username or password.");
    }

    /** 204 after logout (the session is already invalidated by the logout filter). */
    public void logoutSuccess(HttpServletRequest request, HttpServletResponse response,
            Authentication authentication) {
        response.setStatus(204);
    }

    private void writeError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"status\":" + status + ",\"message\":\"" + escape(message)
                + "\",\"timestamp\":" + System.currentTimeMillis() + ",\"errors\":null}");
    }

    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /** Small read-only view of the logged-in person: username and role, never the password hash. */
    public record CurrentUser(String username, String role) {

        public static CurrentUser from(Authentication authentication) {
            String role = authentication.getAuthorities().stream()
                    .map(a -> a.getAuthority())
                    .filter(a -> a.startsWith("ROLE_"))
                    .map(a -> a.substring("ROLE_".length()))
                    .findFirst()
                    .orElse("NONE");
            return new CurrentUser(authentication.getName(), role);
        }
    }
}
