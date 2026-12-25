package com.younes.securetickets.config;

import com.younes.securetickets.audit.AuditService;
import com.younes.securetickets.auth.LoginAttemptService;
import com.younes.securetickets.auth.LoginThrottleFilter;
import com.younes.securetickets.user.UserService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.session.HttpSessionEventPublisher;

@Configuration
@EnableMethodSecurity // active @PreAuthorize
public class SecurityConfig {

    private static final String CSP = "default-src 'none'; script-src 'self'; style-src 'self'; "
            + "connect-src 'self'; img-src 'self'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, LoginAttemptService attempts, AuditService audit,
                                            SessionRegistry sessions) throws Exception {
        AuthenticationSuccessHandler onSuccess = (request, response, authentication) -> {
            attempts.recordSuccess(authentication.getName(), request.getRemoteAddr());
            audit.record("LOGIN_SUCCESS", authentication.getName(), request.getRemoteAddr());
            response.setStatus(HttpStatus.NO_CONTENT.value());
        };
        AuthenticationFailureHandler onFailure = (request, response, exception) -> {
            String email = UserService.normalize(request.getParameter("username"));
            attempts.recordFailure(email, request.getRemoteAddr());
            audit.record("LOGIN_FAILURE", email, request.getRemoteAddr());
            // Meme reponse que le compte existe ou non
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
        };

        http
            // 1. Qui a le droit d'aller ou ? Tout ce qui n'est pas liste est refuse.
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/", "/index.html", "/app.js", "/style.css", "/favicon.svg", "/error").permitAll()
                .requestMatchers("/actuator/health").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/**").authenticated()
                .anyRequest().denyAll())
            // 2. Jeton CSRF : cookie XSRF-TOKEN, renvoye par le JavaScript dans l'en-tete X-XSRF-TOKEN
            .csrf(csrf -> csrf.spa())
            // 3. Connexion par email et mot de passe, avec session cote serveur
            .formLogin(form -> form
                .loginPage("/")
                .loginProcessingUrl("/api/auth/login")
                .successHandler(onSuccess)
                .failureHandler(onFailure))
            .addFilterBefore(new LoginThrottleFilter(attempts), UsernamePasswordAuthenticationFilter.class)
            .logout(logout -> logout
                .logoutUrl("/api/auth/logout")
                .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
            // 4. Une API repond 401, elle ne redirige pas vers une page de connexion
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .requestCache(cache -> cache.disable())
            // 5. Registre des sessions : permet de deconnecter un utilisateur dont le role change
            .sessionManagement(session -> session
                .maximumSessions(5)
                .sessionRegistry(sessions)
                .expiredSessionStrategy(event -> event.getResponse().setStatus(HttpStatus.UNAUTHORIZED.value())))
            // 6. En-tetes : le navigateur n'execute que nos propres scripts
            .headers(headers -> headers
                .contentSecurityPolicy(csp -> csp.policyDirectives(CSP)));
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    @Bean
    HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }
}
