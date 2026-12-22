package com.intermond.config;

import com.intermond.web.GraphWebhookController;
import com.intermond.web.SignInSuccessHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.client.JdbcOAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.web.util.UriComponentsBuilder;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, SignInSuccessHandler onSignIn,
            @Value("${intermond.entra-logout-uri}") String entraLogoutUri) throws Exception {
        http.authorizeHttpRequests(auth -> auth
                        .requestMatchers("/login", "/static/**", "/actuator/health/**", GraphWebhookController.PATH).permitAll()
                        .anyRequest().authenticated())
                // Microsoft has no CSRF token; its calls are checked by the shared client state instead.
                .csrf(csrf -> csrf.ignoringRequestMatchers(GraphWebhookController.PATH))
                .oauth2Login(login -> login.loginPage("/login").successHandler(onSignIn))
                .logout(logout -> logout.logoutSuccessHandler(entraLogout(entraLogoutUri)));
        return http.build();
    }

    /** Keeps Graph tokens in Postgres, so background syncs survive a restart or a new pod. */
    @Bean
    OAuth2AuthorizedClientService authorizedClientService(JdbcOperations jdbc,
            ClientRegistrationRepository registrations) {
        return new JdbcOAuth2AuthorizedClientService(jdbc, registrations);
    }

    /** Also signs the user out of Microsoft, then sends them back to our start page. */
    private static LogoutSuccessHandler entraLogout(String entraLogoutUri) {
        return (request, response, authentication) -> {
            String home = ServletUriComponentsBuilder.fromContextPath(request).path("/").toUriString();
            response.sendRedirect(UriComponentsBuilder.fromUriString(entraLogoutUri)
                    .queryParam("post_logout_redirect_uri", home).encode().toUriString());
        };
    }
}
