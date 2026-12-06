package com.clinic.controller;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.clinic.dto.response.CsrfTokenDTO;
import com.clinic.dto.response.CurrentUserDTO;
import com.clinic.security.SecurityResponseHandlers.CurrentUser;

/**
 * Two small GET endpoints for the browser. Login and logout themselves are handled by Spring Security's
 * filter chain (POST /api/auth/login and POST /api/auth/logout), so no controller method exists for them.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    /**
     * Safe bootstrap: returns the CURRENT csrf token for this session. Public, because the login request itself
     * needs a token. The token is useless to an attacker's page: the browser will not let another origin read this
     * response, and the cookie alone is not enough to pass the CSRF check.
     */
    @GetMapping("/csrf")
    public CsrfTokenDTO csrf(HttpServletRequest request) {
        CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (token == null) {
            throw new IllegalStateException("CSRF protection is not active");
        }
        return new CsrfTokenDTO(token.getHeaderName(), token.getParameterName(), token.getToken());
    }

    /** Who am I? 401 if there is no valid session (the filter chain answers before this method runs). */
    @GetMapping("/me")
    public CurrentUserDTO me(Authentication authentication) {
        CurrentUser user = CurrentUser.from(authentication);
        return new CurrentUserDTO(user.username(), user.role());
    }
}
