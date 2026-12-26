package com.intermond.demo;

import com.intermond.domain.LoadDetails;
import com.intermond.domain.LoadStatus;
import com.intermond.domain.TruckDetails;
import com.intermond.domain.TruckStatus;
import com.intermond.port.AiAnalyzer;
import com.intermond.port.DriveClient;
import com.intermond.port.MailClient;
import com.intermond.service.CompanyService;
import com.intermond.service.FleetService;
import com.intermond.service.MatchService;
import com.intermond.service.SyncCoordinator;
import com.intermond.service.UserService;
import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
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
    ApplicationRunner demoSignIn(UserService users, CompanyService companies, SyncCoordinator syncs,
            FleetService fleet, MatchService matches) {
        return args -> {
            users.recordSignIn(OID, NAME);
            users.recordSignIn("demo-colleague", "Maria Petrova");
            companies.setOurCompany("Demo Freight");
            syncs.requestMailSync(OID, 10);
            syncs.requestFileSync(OID);
            fleet.saveTruck(null, null, new TruckDetails("CB 1234 AB", "Volvo FH", "Sofia, BG", LocalDate.now(),
                    new BigDecimal("24000"), TruckStatus.FREE, null), NAME);
            fleet.saveTruck(null, null, new TruckDetails("PB 5678 CD", "MAN TGX", "Plovdiv, BG",
                    LocalDate.now().plusDays(2), new BigDecimal("18000"), TruckStatus.FREE, "Two drivers"), NAME);
            fleet.saveLoad(null, null, new LoadDetails("Steelworks OOD", true, "Plovdiv, BG", "Hamburg, DE",
                    LocalDate.now().plusDays(3), new BigDecimal("22000"), LoadStatus.OPEN, null), NAME);
            fleet.saveLoad(null, null, new LoadDetails("Acme Logistics", false, "Sofia, BG", "Munich, DE",
                    LocalDate.now().plusDays(1), new BigDecimal("8000"), LoadStatus.OPEN, "Pallets"), NAME);
            fleet.loads().stream().filter(load -> Boolean.TRUE.equals(load.getDetails().contract()))
                    .forEach(load -> fleet.setTarget(OID, load.getId(), new BigDecimal("1400")));
            matches.refresh();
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
