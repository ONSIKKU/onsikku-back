package com.onsikku.onsikku_back.domain.admin;

import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.Principal;

@Hidden
@RestController
public class AdminPageController {

    @GetMapping(value = {"/admin", "/admin/"}, produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<Resource> dashboard() {
        return page("index.html");
    }

    @GetMapping(value = "/admin/login", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<Resource> login() {
        return page("login.html");
    }

    @GetMapping("/admin/api/csrf")
    public CsrfResponse csrf(CsrfToken token) {
        return new CsrfResponse(token.getParameterName(), token.getToken());
    }

    @GetMapping("/admin/api/session")
    public SessionResponse session(Principal principal, CsrfToken token) {
        return new SessionResponse(principal.getName(), token.getHeaderName(), token.getToken());
    }

    private ResponseEntity<Resource> page(String file) {
        return ResponseEntity.ok()
                .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
                .body(new ClassPathResource("static/admin/" + file));
    }

    public record CsrfResponse(String parameterName, String token) {}

    public record SessionResponse(String username, String csrfHeaderName, String csrfToken) {}
}
