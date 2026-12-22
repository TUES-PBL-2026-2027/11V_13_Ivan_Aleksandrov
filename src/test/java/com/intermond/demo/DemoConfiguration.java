package com.intermond.demo;

import com.intermond.port.AiAnalyzer;
import com.intermond.port.DriveClient;
import com.intermond.port.MailClient;
import com.intermond.service.CompanyService;
import com.intermond.service.SyncCoordinator;
import com.intermond.service.UserService;
import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.Ordered;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

/** Replaces Microsoft and Claude with invented data and signs every visitor in as the same demo user. */
@TestConfiguration(proxyBeanMethods = false)
class DemoConfiguration {

    private static final String OID = "demo-user";
    private static final String NAME = "Demo User";

    @Bean
    @Primary
    MailClient demoMail() {
        return new DemoMailbox();
    }

    @Bean
    @Primary
    DriveClient demoDrive() {
        return new DemoDrive();
    }

    @Bean
    @Primary
    AiAnalyzer demoAi() {
        return new DemoAnalyzer();
    }

    @Bean
    ApplicationRunner demoSignIn(UserService users, CompanyService companies, SyncCoordinator syncs) {
        return args -> {
            users.recordSignIn(OID, NAME);
            companies.setOurCompany("Demo Freight");
            syncs.requestMailSync(OID, 10);
            syncs.requestFileSync(OID);
        };
    }

    /** Puts a signed-in user in every new session, before Spring Security looks for one. */
    @Bean
    FilterRegistrationBean<Filter> alwaysSignedIn() {
        Filter filter = (request, response, chain) -> {
            var session = ((HttpServletRequest) request).getSession();
            String key = HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY;
            if (session.getAttribute(key) == null) {
                session.setAttribute(key, new SecurityContextImpl(demoUser()));
            }
            chain.doFilter(request, response);
        };
        var registration = new FilterRegistrationBean<>(filter);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }

    private static OAuth2AuthenticationToken demoUser() {
        var authorities = AuthorityUtils.createAuthorityList("OIDC_USER");
        var token = new OidcIdToken("demo", Instant.now(), Instant.MAX, Map.of("sub", OID, "name", NAME));
        return new OAuth2AuthenticationToken(new DefaultOidcUser(authorities, token), List.copyOf(authorities), "entra");
    }
}
