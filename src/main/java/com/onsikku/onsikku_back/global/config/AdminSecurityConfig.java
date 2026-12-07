package com.onsikku.onsikku_back.global.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;

import java.util.regex.Pattern;

@Configuration
public class AdminSecurityConfig {

    private static final Pattern BCRYPT_HASH =
            Pattern.compile("\\$2[aby]\\$(?:0[4-9]|[12][0-9]|3[01])\\$[./0-9A-Za-z]{53}");

    @Bean
    @Order(1)
    public SecurityFilterChain adminFilterChain(
            HttpSecurity http,
            PasswordEncoder passwordEncoder,
            @Value("${onsikku.admin.username:admin}") String username,
            @Value("${onsikku.admin.password-hash:}") String passwordHash) throws Exception {
        InMemoryUserDetailsManager accountStore = new InMemoryUserDetailsManager();
        if (!passwordHash.isBlank()) {
            if (!BCRYPT_HASH.matcher(passwordHash).matches()) {
                throw new IllegalArgumentException("ONSIKKU_ADMIN_PASSWORD_HASH must be a BCrypt hash");
            }
            accountStore.createUser(User.withUsername(username).password(passwordHash).roles("ADMIN").build());
        }

        DaoAuthenticationProvider adminAuthentication = new DaoAuthenticationProvider(accountStore);
        adminAuthentication.setPasswordEncoder(passwordEncoder);
        LoginUrlAuthenticationEntryPoint loginPage = new LoginUrlAuthenticationEntryPoint("/admin/login");
        loginPage.setFavorRelativeUris(true);

        http
                .securityMatcher("/admin", "/admin/**")
                .authenticationManager(new ProviderManager(adminAuthentication))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/admin/login", "/admin/api/csrf", "/admin/admin.css", "/admin/admin.js").permitAll()
                        .anyRequest().hasRole("ADMIN"))
                .requestCache(AbstractHttpConfigurer::disable)
                .exceptionHandling(exceptions -> exceptions
                        .defaultAuthenticationEntryPointFor(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                                PathPatternRequestMatcher.withDefaults().matcher("/admin/api/**"))
                        .defaultAuthenticationEntryPointFor(loginPage, AnyRequestMatcher.INSTANCE))
                .formLogin(form -> form
                        .loginPage("/admin/login")
                        .loginProcessingUrl("/admin/login")
                        .defaultSuccessUrl("/admin", true)
                        .failureUrl("/admin/login?error"))
                .logout(logout -> logout
                        .logoutUrl("/admin/logout")
                        .logoutSuccessUrl("/admin/login?logout"))
                .headers(headers -> headers.contentSecurityPolicy(csp -> csp.policyDirectives(
                        "default-src 'self'; object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'")));

        return http.build();
    }
}
