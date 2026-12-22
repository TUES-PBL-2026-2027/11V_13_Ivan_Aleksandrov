package com.intermond.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intermond.TestcontainersConfiguration;
import com.intermond.port.AiAnalyzer;
import com.intermond.port.DriveClient;
import com.intermond.port.MailClient;
import com.intermond.service.SyncCoordinator;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Asks Spring for the addresses, so a new page is checked too. Set up like AppFlowTest, to share its context. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = {"CLIENT_ID=test-client", "CLIENT_SECRET=test-secret", "TENANT_ID=test-tenant",
        "ANTHROPIC_API_KEY=test-key", "GRAPH_CLIENT_STATE=shared-secret"})
@AutoConfigureMockMvc
class AccessControlTest {

    private static final Set<String> PUBLIC = Set.of("/login", "/graph/notifications");

    private record Address(HttpMethod method, String path) {
    }

    @Autowired
    private MockMvc web;
    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mappings;
    @MockitoBean
    private MailClient mailbox;
    @MockitoBean
    private DriveClient drive;
    @MockitoBean
    private AiAnalyzer analyzer;
    @MockitoBean
    private SyncCoordinator syncs;

    @Test
    void everyPrivateAddress_sendsVisitorsToTheLoginPage() throws Exception {
        assertThat(privateAddresses()).hasSizeGreaterThan(10);
        for (Address address : privateAddresses()) {
            web.perform(request(address.method(), address.path()).with(csrf()))
                    .andExpect(status().is3xxRedirection()).andExpect(header().string("Location", endsWith("/login")));
        }
        web.perform(get("/actuator/env")).andExpect(status().is3xxRedirection());
        verifyNoInteractions(mailbox, analyzer, syncs);
    }

    @Test
    void everyChange_isRefusedWithoutACsrfToken() throws Exception {
        for (Address address : privateAddresses()) {
            if (address.method() != HttpMethod.GET) {
                web.perform(request(address.method(), address.path()).with(oidcLogin()))
                        .andExpect(status().isForbidden());
            }
        }
        web.perform(post("/logout").with(oidcLogin())).andExpect(status().isForbidden());
        verifyNoInteractions(analyzer, syncs);
    }

    @Test
    void loginAndHealth_arePublic() throws Exception {
        for (String path : List.of("/login", "/actuator/health", "/actuator/health/readiness")) {
            web.perform(get(path)).andExpect(status().isOk());
        }
    }

    private List<Address> privateAddresses() {
        return mappings.getHandlerMethods().keySet().stream()
                .flatMap(mapping -> mapping.getMethodsCondition().getMethods().stream()
                        .flatMap(method -> mapping.getPatternValues().stream()
                                .map(path -> new Address(method.asHttpMethod(), path.replace("{id}", "1")))))
                .filter(address -> !PUBLIC.contains(address.path())).toList();
    }
}
