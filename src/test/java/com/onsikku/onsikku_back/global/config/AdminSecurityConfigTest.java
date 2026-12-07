package com.onsikku.onsikku_back.global.config;

import com.jayway.jsonpath.JsonPath;
import com.onsikku.onsikku_back.domain.admin.AdminPageController;
import com.onsikku.onsikku_back.domain.member.domain.FamilyRole;
import com.onsikku.onsikku_back.domain.member.domain.Member;
import com.onsikku.onsikku_back.domain.member.domain.Role;
import com.onsikku.onsikku_back.domain.member.repository.MemberRepository;
import com.onsikku.onsikku_back.global.auth.service.CustomUserDetailsService;
import com.onsikku.onsikku_back.global.jwt.JwtAuthenticationFilter;
import com.onsikku.onsikku_back.global.jwt.JwtProvider;
import com.onsikku.onsikku_back.global.redis.RedisService;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.security.Principal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(AdminSecurityConfigTest.WebConfig.class)
@TestPropertySource(properties = {
    "onsikku.admin.username=operations",
    "jwt.secret=mock-mvc-secret-used-for-isolation-tests",
    "jwt.access-expiration=300000",
    "jwt.refresh-expiration=300000"
})
class AdminSecurityConfigTest {

    private static final String PASSWORD = "mock-mvc-admin-password";
    private static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode(PASSWORD);
    private static final Member MEMBER = Member.builder()
        .id(UUID.randomUUID())
        .role(Role.MEMBER)
        .familyRole(FamilyRole.MOTHER)
        .nickname("테스트 회원")
        .build();

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter securityFilterChain;

    @Autowired
    private JwtProvider jwtProvider;

    @Autowired
    private CustomUserDetailsService appUsers;

    private MockMvc mvc;

    @DynamicPropertySource
    static void adminCredential(DynamicPropertyRegistry properties) {
        properties.add("onsikku.admin.password-hash", () -> PASSWORD_HASH);
    }

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
    }

    @Test
    void browserAndApiRejectUnauthenticatedRequests() throws Exception {
        mvc.perform(get("/admin"))
            .andExpect(status().isFound())
            .andExpect(header().string("Location", "/admin/login"));
        mvc.perform(get("/admin/"))
            .andExpect(status().isFound())
            .andExpect(header().string("Location", "/admin/login"));
        mvc.perform(get("/admin/login"))
            .andExpect(status().isOk());
        mvc.perform(get("/admin/api/session"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void adminCredentialsAndCsrfAreRequiredForSession() throws Exception {
        mvc.perform(post("/admin/login").param("username", "operations").param("password", PASSWORD))
            .andExpect(status().isForbidden());

        MvcResult csrf = mvc.perform(get("/admin/api/csrf"))
            .andExpect(status().isOk())
            .andReturn();
        mvc.perform(post("/admin/login")
                .session((MockHttpSession) csrf.getRequest().getSession(false))
                .param(field(csrf, "parameterName"), field(csrf, "token"))
                .param("username", "operations")
                .param("password", "incorrect-password"))
            .andExpect(status().isFound())
            .andExpect(header().string("Location", endsWith("/admin/login?error")));
        verify(appUsers, never()).loadUserByUsername("operations");
    }

    @Test
    void adminSessionIsSeparateFromMemberJwtAndLogoutRequiresCsrf() throws Exception {
        String memberToken = "Bearer " + jwtProvider.generateAccessTokenFromMember(MEMBER);
        mvc.perform(get("/api/security-test/identity").header("Authorization", memberToken))
            .andExpect(status().isOk())
            .andExpect(content().string(FamilyRole.MOTHER.name()));
        mvc.perform(get("/admin/api/session").header("Authorization", memberToken))
            .andExpect(status().isUnauthorized());

        MockHttpSession adminSession = login();
        mvc.perform(get("/admin").session(adminSession)).andExpect(status().isOk());
        mvc.perform(get("/api/auth/security-test/identity").session(adminSession))
            .andExpect(status().isOk())
            .andExpect(content().string("anonymous"));
        mvc.perform(get("/api/security-test/identity").session(adminSession))
            .andExpect(status().isUnauthorized());

        MvcResult session = mvc.perform(get("/admin/api/session").session(adminSession))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value("operations"))
            .andReturn();
        mvc.perform(post("/admin/logout").session(adminSession))
            .andExpect(status().isForbidden());
        mvc.perform(post("/admin/logout").session(adminSession)
                .header(field(session, "csrfHeaderName"), field(session, "csrfToken")))
            .andExpect(status().isFound())
            .andExpect(header().string("Location", endsWith("/admin/login?logout")));
        assertThat(adminSession.isInvalid()).isTrue();
    }

    private MockHttpSession login() throws Exception {
        MvcResult csrf = mvc.perform(get("/admin/api/csrf"))
            .andExpect(status().isOk())
            .andReturn();
        MvcResult login = mvc.perform(post("/admin/login")
                .session((MockHttpSession) csrf.getRequest().getSession(false))
                .param(field(csrf, "parameterName"), field(csrf, "token"))
                .param("username", "operations")
                .param("password", PASSWORD))
            .andExpect(status().isFound())
            .andExpect(header().string("Location", endsWith("/admin")))
            .andReturn();
        return (MockHttpSession) login.getRequest().getSession(false);
    }

    private static String field(MvcResult result, String name) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$." + name);
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableWebMvc
    @EnableWebSecurity
    @Import({AdminSecurityConfig.class, SecurityConfig.class, AdminPageController.class, IdentityController.class})
    static class WebConfig {

        @Bean
        JwtProvider jwtProvider() {
            return new JwtProvider();
        }

        @Bean
        CustomUserDetailsService customUserDetailsService() {
            MemberRepository members = mock(MemberRepository.class);
            when(members.findById(MEMBER.getId())).thenReturn(Optional.of(MEMBER));
            return spy(new CustomUserDetailsService(members));
        }

        @Bean
        JwtAuthenticationFilter jwtAuthenticationFilter(JwtProvider jwtProvider, CustomUserDetailsService users) {
            return new JwtAuthenticationFilter(mock(RedisService.class), jwtProvider, users);
        }
    }

    @RestController
    @TestComponent
    static class IdentityController {

        @GetMapping({"/api/auth/security-test/identity", "/api/security-test/identity"})
        String identity(Principal principal) {
            return principal == null ? "anonymous" : principal.getName();
        }
    }
}
