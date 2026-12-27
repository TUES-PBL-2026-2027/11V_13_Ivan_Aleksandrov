package com.intermond.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intermond.TestcontainersConfiguration;
import com.intermond.domain.Board;
import com.intermond.domain.DealStatus;
import com.intermond.domain.DriveFile;
import com.intermond.domain.Find;
import com.intermond.domain.LoadData;
import com.intermond.domain.LoadDetails;
import com.intermond.domain.LoadStatus;
import com.intermond.domain.MailKind;
import com.intermond.domain.MailMessage;
import com.intermond.domain.MailRank;
import com.intermond.domain.MailText;
import com.intermond.domain.OfferDetails;
import com.intermond.domain.OfferKind;
import com.intermond.domain.PriceSuggestion;
import com.intermond.domain.Role;
import com.intermond.domain.TruckDetails;
import com.intermond.domain.TruckStatus;
import com.intermond.port.AiAnalyzer;
import com.intermond.port.DriveClient;
import com.intermond.port.MailClient;
import com.intermond.repository.DriveFileRepository;
import com.intermond.repository.FindRepository;
import com.intermond.repository.OfferRepository;
import com.intermond.repository.UserRepository;
import com.intermond.service.CompanyService;
import com.intermond.service.DealService;
import com.intermond.service.FleetService;
import com.intermond.service.MailSyncService;
import com.intermond.service.MatchService;
import com.intermond.service.OfferScout;
import com.intermond.service.SyncCoordinator;
import com.intermond.service.TeamService;
import com.intermond.service.UserService;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

/** What a signed-in employee, or the sender of an email, could try. Set up like SpeditorFlowTest, to share its context. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = {"CLIENT_ID=test-client", "CLIENT_SECRET=test-secret", "TENANT_ID=test-tenant",
        "ANTHROPIC_API_KEY=test-key", "GRAPH_CLIENT_STATE=shared-secret"})
@AutoConfigureMockMvc
@Transactional
class SignedInAttackTest {

    private static final String MAIL = "mail-of-ivan";
    private static final String NOT_CLIENT_ADMIN = "Only a client-admin can do this.";
    private static final String NOT_APP_MANAGER = "Only an app-manager can do this.";

    @Autowired
    private MockMvc web;
    @Autowired
    private JdbcTemplate sql;
    @Autowired
    private UserService users;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private DriveFileRepository files;
    @Autowired
    private OfferRepository offers;
    @Autowired
    private FindRepository finds;
    @Autowired
    private CompanyService companies;
    @Autowired
    private TeamService team;
    @Autowired
    private FleetService fleet;
    @Autowired
    private MatchService matches;
    @Autowired
    private DealService deals;
    @Autowired
    private MailSyncService mailSync;
    @MockitoBean
    private MailClient mailbox;
    @MockitoBean
    private DriveClient drive;
    @MockitoBean
    private AiAnalyzer analyzer;
    @MockitoBean
    private OfferScout scout;
    @MockitoBean
    private SyncCoordinator syncs;

    /** A name of its own for each test, because the hourly limits are kept in memory. */
    private final String ivan = "oid-ivan-" + UUID.randomUUID();

    @BeforeEach
    void people() {
        users.recordSignIn("oid-admin", "Anna");
        users.recordSignIn("oid-boss", "Maria");
        users.recordSignIn("oid-other", "Other");
        users.recordSignIn(ivan, "Ivan");
        userRepository.findByEntraOid("oid-admin").orElseThrow().setRole(Role.APP_MANAGER);
        userRepository.findByEntraOid("oid-boss").orElseThrow().setRole(Role.CLIENT_ADMIN);
        userRepository.findByEntraOid(ivan).orElseThrow().setRole(Role.EMPLOYEE);
    }

    // Script and template code in data

    /** Everything others can write is shown on every page with the attack in it: emails, ads, file names, AI answers. */
    @ParameterizedTest
    @ValueSource(strings = {"<script>alert(1)</script>", "\"><img src=x onerror=alert(1)>", "'><svg/onload=alert(1)>",
            "</textarea><script>alert(1)</script>", "</title><iframe src=//evil.test>", "<a href=javascript:alert(1)>x</a>",
            "\" onmouseover=\"alert(1)", "' autofocus onfocus='alert(1)", "<!--<img src=x onerror=alert(1)>-->",
            "${7919*7907}<b>", "[[${7919*7907}]]<b>", "[(${7919*7907})]<b>", "__${7919*7907}__::<b>",
            "*{7919*7907}@{/x}~{login}<b>", "${T(java.lang.Runtime).getRuntime().exec('id')}<b>"})
    void hostileText_isShownAsTextOnEveryPage(String attack) throws Exception {
        String place = attack + ", BG";
        syncMail(attack, attack, attack);
        when(mailbox.replies(any(), any())).thenReturn(List.of(mail("reply", attack, attack)));
        when(analyzer.chat(any())).thenReturn(attack);
        when(analyzer.draftReply(any(), any())).thenReturn(attack);
        companies.setOurCompany(attack);
        users.recordSignIn("oid-other", attack);
        DriveFile file = new DriveFile("file", userRepository.findByEntraOid(ivan).orElseThrow(), attack, "https://x.test/" + attack);
        file.analysed(attack, attack);
        files.save(file);
        fleet.saveTruck(null, null, new TruckDetails(attack, attack, place, null, null, TruckStatus.FREE, attack), attack);
        fleet.saveLoad(null, null, new LoadDetails(attack, true, place, place, null, null, LoadStatus.OPEN, attack), attack);
        int truck = fleet.trucks().get(0).getId();
        int load = fleet.loads().get(0).getId();
        OfferDetails hostile = new OfferDetails(Board.OTHER, OfferKind.LOAD, attack, place, place, null, null,
                new BigDecimal("900"), attack, attack, attack, null);
        matches.addPasted(hostile);
        var offer = offers.findAvailable(LocalDate.now()).get(0);
        Find find = new Find(offer, fleet.truck(truck), null);
        find.judge(true, attack);
        BigDecimal price = new BigDecimal("950");
        find.price(new PriceSuggestion(price, price, price, 6), attack, LocalDate.now());
        finds.save(find);
        int todo = todoOf(ivan);

        for (String page : List.of("/", "/mail?id=" + MAIL, "/pending", "/files", "/fleet", "/fleet/truck?id=" + truck,
                "/fleet/load?id=" + load, "/speditor", "/team", "/app-manager", "/todo/" + todo + "/draft")) {
            assertHarmless(attack, page, open("oid-admin".equals(owner(page)) ? "oid-admin" : ivan, page));
        }
        int deal = deals.start(ivan, offer.getId(), truck, null).getId();
        assertHarmless(attack, "deal", open("oid-boss", "/speditor/deal/" + deal));
        assertHarmless(attack, "speditor with a deal", open(ivan, "/speditor"));
        assertHarmless(attack, "zeron", web.perform(get("/zeron/node").param("path", attack).with(user(ivan)))
                .andReturn().getResponse().getContentAsString());
        assertHarmless(attack, "chat", call(ivan, "/prompt", "prompt", attack).andReturn().getResponse().getContentAsString());
        when(analyzer.readOffer(any(), any())).thenReturn(hostile);
        assertHarmless(attack, "read ad", call(ivan, "/speditor/ad", "text", attack).andReturn().getResponse().getContentAsString());
        assertHarmless(attack, "wrong form", call(ivan, "/speditor/offer", "company", attack, "phone", attack, "price", attack)
                .andReturn().getResponse().getContentAsString());
        assertHarmless(attack, "wrong truck", call(ivan, "/fleet/truck", "plate", attack, "note", attack, "capacityKg", attack)
                .andReturn().getResponse().getContentAsString());
        assertHarmless(attack, "login", web.perform(get("/login").param("error", attack).param("x", attack))
                .andReturn().getResponse().getContentAsString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"javascript:alert(1)", "JaVaScRiPt:alert(1)", " javascript:alert(1)", "java\tscript:alert(1)",
            "data:text/html,<script>alert(1)</script>", "vbscript:msgbox(1)", "//evil.test", "http://evil.test"})
    void fileLinks_thatAreNoSafeWebAddress_areNotClickable(String link) throws Exception {
        DriveFile file = new DriveFile("file", userRepository.findByEntraOid(ivan).orElseThrow(), "offer.txt", link);
        file.analysed("contract", "A deal.");
        files.save(file);

        assertThat(open(ivan, "/files")).contains("offer.txt").doesNotContain("evil.test").doesNotContain("alert(1)")
                .doesNotContain("msgbox");
    }

    // Database attacks

    @ParameterizedTest
    @ValueSource(strings = {"' OR '1'='1", "'; DROP TABLE users; --", "x' UNION SELECT entra_oid FROM users --",
            "\\'; DELETE FROM emails; --", "%' OR 1=1 /*", "1); UPDATE users SET role='app_manager'; --", "$$;SELECT pg_sleep(5)$$"})
    void sqlInText_isOnlyText(String attack) throws Exception {
        syncMail("Load", "1200 kg", "Acme");
        web.perform(get("/mail").param("id", attack).with(user(ivan))).andExpect(status().isNotFound());
        call(ivan, "/confirm", "mailId", attack, "company", attack).andExpect(status().isNotFound());
        call(ivan, "/pending", "mailId", MAIL, "company", attack, attack, attack).andExpect(status().isNoContent());
        call(ivan, "/settings/company", "name", attack);
        call(ivan, "/fleet/load", "client", attack, "origin", attack, "destination", attack, "note", attack, "status", "OPEN");
        call(ivan, "/fleet/truck", "plate", attack, "location", attack, "status", "FREE");
        call(ivan, "/confirm", "mailId", MAIL, "company", attack, "newCompany", attack, "origin", attack);

        assertThat(companies.ourCompany()).contains(attack.strip());
        assertThat(companies.isKnown(attack)).isTrue();
        assertThat(fleet.loads()).anyMatch(load -> attack.equals(load.getDetails().client()));
        assertThat(sql.queryForObject("select count(*) from emails", Integer.class)).isEqualTo(1);
        assertThat(sql.queryForObject("select count(*) from users where role = 'app_manager' and entra_oid <> 'oid-admin'",
                Integer.class)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1 OR 1=1", "1;DROP TABLE deals", "99999999999", "0x1", "1e3", "NaN", "../1"})
    void idsThatAreNoNumbers_areRefused(String id) throws Exception {
        web.perform(get("/fleet/load").param("id", id).with(user(ivan))).andExpect(status().is4xxClientError());
        web.perform(get("/speditor/deal/{id}", id).with(user(ivan))).andExpect(status().is4xxClientError());
        web.perform(post("/app-manager/{id}/role", id).param("role", "APP_MANAGER").with(user("oid-admin")).with(csrf()))
                .andExpect(status().is4xxClientError());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/speditor/deal/-1", "/speditor/deal/2147483647", "/fleet/load?id=-1", "/fleet/truck?id=0",
            "/todo/2147483647/draft", "/mail?id=", "/mail?id=../../etc/passwd"})
    void entriesThatDoNotExist_areNotFound(String page) throws Exception {
        web.perform(get(page).with(user(ivan))).andExpect(status().isNotFound());
    }

    /** Postgres cannot store the character NUL, so it must not become a server error. */
    @ParameterizedTest
    @CsvSource({"/settings/company, name", "/fleet/load, note", "/fleet/truck, plate", "/speditor/offer, company", "/pending, company",
            "/confirm, company", "/pending, mailId", "/confirm, mailId"})
    void nulCharacter_isNoServerError(String path, String field) throws Exception {
        syncMail("Load", "1200 kg", "Acme");
        var form = new java.util.TreeMap<>(java.util.Map.of("mailId", MAIL, "company", "Acme", "client", "Acme",
                "origin", "Ruse, BG", "destination", "Vienna, AT", "location", "Ruse, BG", "plate", "RS1"));
        form.put("status", path.contains("truck") ? "FREE" : "OPEN");
        form.put("board", "OTHER");
        form.put("kind", "LOAD");
        form.put(field, "a\0b");
        String[] params = form.entrySet().stream().flatMap(e -> java.util.stream.Stream.of(e.getKey(), e.getValue()))
                .toArray(String[]::new);

        assertThat(call(ivan, path, params).andReturn().getResponse().getStatus()).isLessThan(500);
    }

    // Data of other users

    @Test
    void anotherUsersMail_canNotBeReadAnsweredConfirmedOrClosed() throws Exception {
        syncMail("Secret load", "1200 kg", "Acme");
        int todo = todoOf(ivan);
        clearInvocations(mailbox, analyzer);

        for (String oid : List.of("oid-other", "oid-boss", "oid-admin", "oid-unknown")) {
            web.perform(get("/mail").param("id", MAIL).with(user(oid))).andExpect(status().isNotFound());
            web.perform(get("/todo/" + todo + "/draft").with(user(oid))).andExpect(status().isNotFound());
            call(oid, "/todo/" + todo + "/done").andExpect(status().isNotFound());
            call(oid, "/todo/" + todo + "/dismissed").andExpect(status().isNotFound());
            call(oid, "/confirm", "mailId", MAIL, "company", "Evil").andExpect(status().isNotFound());
            call(oid, "/pending", "mailId", MAIL, "company", "Evil").andExpect(status().isNotFound());
            for (String page : List.of("/", "/pending")) {
                assertThat(open(oid, page)).doesNotContain("Secret load");
            }
        }

        assertThat(sql.queryForObject("select status from todos where id = ?", String.class, todo)).isEqualTo("open");
        assertThat(sql.queryForObject("select count(*) from pending_confirmations", Integer.class)).isZero();
        assertThat(companies.isKnown("Evil")).isFalse();
        verifyNoInteractions(mailbox, analyzer);
    }

    @Test
    void anotherUsersFiles_areNotListed() throws Exception {
        files.save(new DriveFile("file", userRepository.findByEntraOid(ivan).orElseThrow(), "salaries.txt", "https://x.test"));

        assertThat(open("oid-admin", "/files")).doesNotContain("salaries.txt");
        assertThat(open(ivan, "/files")).contains("salaries.txt");
    }

    /** The user always comes from the session, never from the request. */
    @Test
    void aUserNamedInTheRequest_isIgnored() throws Exception {
        syncMail("Secret load", "1200 kg", "Acme");

        web.perform(get("/").param("user", ivan).param("entraOid", ivan).param("name", ivan).header("X-User", ivan)
                        .header("X-Forwarded-User", ivan).header("Authorization", "Bearer " + ivan).with(user("oid-other")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Secret load"))));
    }

    // Rights

    @ParameterizedTest
    @ValueSource(strings = {"oid-employee", "oid-unknown"})
    void employeesAndUnknownAccounts_canNotDoWhatClientAdminsDo(String oid) throws Exception {
        if (oid.equals("oid-employee")) {
            users.recordSignIn(oid, "Employee");
        }
        int deal = dealAt("1000");
        call(ivan, "/speditor/deal/" + deal + "/price", "price", "100");

        for (String action : List.of("target", "approve", "reject")) {
            call(oid, "/speditor/deal/" + deal + "/" + action, "price", "100").andExpect(flash().attribute("notice", NOT_CLIENT_ADMIN));
        }
        int load = fleet.loads().get(0).getId();
        call(oid, "/fleet/load/" + load + "/target", "price", "1").andExpect(flash().attribute("notice", NOT_CLIENT_ADMIN));
        call(oid, "/team/tolerance", "percent", "100").andExpect(flash().attribute("notice", NOT_CLIENT_ADMIN));

        assertThat(deals.find(deal).getStatus()).isEqualTo(DealStatus.PRICE_CHECK);
        assertThat(deals.find(deal).getTargetPrice()).isEqualByComparingTo("1000");
        assertThat(team.tolerance()).isEqualTo(5);
    }

    @Test
    void nobodyCanRaiseTheirOwnRole_orChangeRolesWithoutBeingAppManager() throws Exception {
        for (String oid : List.of(ivan, "oid-boss", "oid-unknown")) {
            for (Role role : Role.values()) {
                for (String target : List.of(ivan, "oid-boss", "oid-admin")) {
                    call(oid, "/app-manager/" + idOf(target) + "/role", "role", role.name())
                            .andExpect(flash().attribute("notice", NOT_APP_MANAGER));
                }
            }
        }
        call("oid-admin", "/app-manager/" + idOf("oid-admin") + "/role", "role", "EMPLOYEE")
                .andExpect(flash().attribute("notice", "Another app-manager must change your role."));
        call("oid-admin", "/app-manager/" + idOf(ivan) + "/role", "role", "ROOT").andExpect(status().isBadRequest());

        assertThat(users.has(ivan, Role.CLIENT_ADMIN)).isFalse();
        assertThat(users.has("oid-boss", Role.APP_MANAGER)).isFalse();
        assertThat(users.has("oid-admin", Role.APP_MANAGER)).isTrue();
    }

    /** Rights are read at every request, so an account that lost its role does not keep it until it signs out. */
    @Test
    void aLostRole_endsAtOnce() throws Exception {
        call("oid-admin", "/app-manager/" + idOf("oid-boss") + "/role", "role", "EMPLOYEE");

        call("oid-boss", "/team/tolerance", "percent", "100").andExpect(flash().attribute("notice", NOT_CLIENT_ADMIN));
    }

    /** Fields that the forms do not have, among them the ones of the Spring4Shell attack. */
    @Test
    void extraFields_changeNothing() throws Exception {
        String[] extra = {"targetPrice", "1", "target", "1", "updatedBy", "Evil", "by", "Evil", "approved", "true", "status.name", "x",
                "agreedPrice", "1", "user.role", "APP_MANAGER", "role", "APP_MANAGER", "dismissed", "true", "deal.status", "AGREED",
                "class.classLoader.defaultAssertionStatus", "true", "class.classLoader.URLs[0]", "http://evil.test"};
        call(ivan, "/fleet/load", "client", "Acme", "origin", "Ruse, BG", "destination", "Vienna, AT", "status", "OPEN",
                "class.module.classLoader.resources.context.parent.pipeline.first.pattern", "evil").andExpect(status().isBadRequest());
        call(ivan, "/fleet/load", with(extra, "client", "Acme", "origin", "Ruse, BG", "destination", "Vienna, AT", "status", "OPEN"))
                .andExpect(status().is3xxRedirection());
        var load = fleet.loads().get(0);
        assertThat(load.getTargetPrice()).isNull();
        assertThat(load.getUpdatedBy()).isEqualTo("Ivan");

        int deal = dealAt("1000");
        call(ivan, "/speditor/deal/" + deal + "/price", with(extra, "price", "100"));
        assertThat(deals.find(deal).getStatus()).isEqualTo(DealStatus.PRICE_CHECK);
        assertThat(deals.find(deal).isApproved()).isFalse();
        assertThat(users.has(ivan, Role.CLIENT_ADMIN)).isFalse();
    }

    // Prices and emails

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "0.001", "NaN", "Infinity", "1e99", "1E999999999", "1E-999999999", "12345678901", "", "abc"})
    void impossiblePrices_areRefused(String price) throws Exception {
        int deal = dealAt("1000");
        for (String path : List.of("/speditor/deal/" + deal + "/price", "/speditor/deal/" + deal + "/target",
                "/fleet/load/" + fleet.loads().get(0).getId() + "/target")) {
            call("oid-boss", path, "price", price).andExpect(status().isBadRequest());
        }
        assertThat(deals.find(deal).getTargetPrice()).isEqualByComparingTo("1000");
    }

    /** Written out in full, such a number has a billion digits and uses up all memory. */
    @ParameterizedTest
    @CsvSource({"/speditor/offer, price", "/speditor/offer, weightKg", "/fleet/load, weightKg", "/fleet/truck, capacityKg"})
    void hugeExponents_areNotWrittenOut(String path, String field) {
        quickly(() -> assertThat(call(ivan, path, field, "1E30000000").andReturn().getResponse().getContentAsString())
                .hasSizeLessThan(100_000));
    }

    /** Text that a person reads as 100 EUR, written so that a simple check could miss it. */
    @ParameterizedTest
    @ValueSource(strings = {"100 EUR", "100EUR", "100 \u200BEUR", "1\u200B00 EUR", "100 E\u00ADUR", "\uFF11\uFF10\uFF10 EUR",
            "100 \uFF25\uFF35\uFF32", "100\u2009EUR", "100\u3000EUR", "\u0661\u0660\u0660 EUR", "100\nEUR", "100 eUrO", "100,00 \u20AC", "\uD835\uDFCF\uD835\uDFCE\uD835\uDFCE EUR"})
    void aPriceFarFromTheTarget_isFoundHoweverItIsWritten(String price) throws Exception {
        int deal = dealAt("1000");

        call(ivan, "/speditor/deal/" + deal + "/send", "text", "We agree on " + price + " for it.");

        verify(mailbox, never()).send(any(), any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"a@b.test,c@d.test", "a@b.test;c@d.test", "a@b.test\r\nBcc: c@d.test", "a@b.test c@d.test", "not an address"})
    void anAddressThatNamesMorePeople_isRefused(String email) throws Exception {
        int before = offers.findAvailable(LocalDate.now()).size();

        call(ivan, "/speditor/offer", "board", "OTHER", "kind", "TRUCK", "company", "Acme", "origin", "Ruse, BG", "email", email)
                .andExpect(status().isOk());

        assertThat(offers.findAvailable(LocalDate.now())).hasSize(before);
    }

    /** The recipient and the sender are fixed by the deal and the session. */
    @Test
    void theRecipientAndSubject_canNotBeChosenInTheRequest() throws Exception {
        int deal = dealAt("1000");

        call(ivan, "/speditor/deal/" + deal + "/send", "text", "Is it free?", "to", "evil@evil.test", "email", "evil@evil.test",
                "subject", "Evil", "entraOid", "oid-boss");

        verify(mailbox).send(eq(ivan), eq("hans@danube.test"), org.mockito.ArgumentMatchers.startsWith("Enquiry"), eq("Is it free?"));
    }

    // Costs and size

    @Test
    void aVeryLongEmail_isRefused() throws Exception {
        int deal = dealAt("1000");

        quickly(() -> call(ivan, "/speditor/deal/" + deal + "/send", "text", "1 ".repeat(5_001)).andExpect(status().isBadRequest()));
        verify(mailbox, never()).send(any(), any(), any(), any());
    }

    /** Texts that make a careless search pattern try endlessly many combinations. */
    @ParameterizedTest
    @ValueSource(strings = {"1 000", "1", "1 ", " 000", "EUR", "EUR ", "price ", "1.", ",123", "евро 1 "})
    void repeatedText_isCheckedQuickly(String part) throws Exception {
        int deal = dealAt("1000");

        quickly(() -> call(ivan, "/speditor/deal/" + deal + "/send", "text", part.repeat(10_000 / part.length()) + "!"));
    }

    /** Every page that asks the AI for one user counts against the same hourly limit. */
    @Test
    void askingTheAi_isLimitedPerUserOnEveryPage() throws Exception {
        syncMail("Load", "1200 kg", "Acme");
        int todo = todoOf(ivan);
        for (int i = 0; i < 25; i++) {
            web.perform(get("/todo/" + todo + "/draft").with(user(ivan)));
        }
        call(ivan, "/prompt", "prompt", "hi");
        call(ivan, "/speditor/ad", "text", "ad");
        call(ivan, "/fleet/ai", "text", "truck");

        verify(analyzer, times(20)).draftReply(any(), any());
        verify(analyzer, never()).chat(any());
        verify(analyzer, never()).readOffer(any(), any());
        verify(analyzer, never()).readFleetChange(any(), any(), any());
    }

    @ParameterizedTest
    @CsvSource({"/prompt, prompt", "/speditor/ad, text", "/fleet/ai, text"})
    void textsThatAreTooLong_neverReachTheAi(String path, String field) throws Exception {
        call(ivan, path, field, "x".repeat(10_001)).andExpect(status().isBadRequest());

        verifyNoInteractions(analyzer);
    }

    @ParameterizedTest
    @ValueSource(strings = {"-5", "0", "2147483647", "-2147483648"})
    void anyNumberOfEmails_isLimited(String count) throws Exception {
        web.perform(get("/").param("count", count).with(user(ivan))).andExpect(status().isOk());
        call(ivan, "/more", "count", count);

        verify(syncs).requestMailSync(eq(ivan), org.mockito.ArgumentMatchers.intThat(size -> size >= 10 && size <= 100));
    }

    private void syncMail(String subject, String body, String company) {
        when(mailbox.inbox(any(), anyInt())).thenReturn(List.of(mail(MAIL, subject, body)));
        when(mailbox.message(ivan, MAIL)).thenReturn(mail(MAIL, subject, body));
        when(analyzer.classify(any(), any())).thenReturn(MailKind.LOAD);
        when(analyzer.extractLoad(any(), any())).thenReturn(new LoadData(company, company, company, null));
        when(analyzer.rank(any())).thenReturn(List.of(new MailRank(0, 1, body)));
        mailSync.sync(ivan, 10);
    }

    private static MailMessage mail(String id, String subject, String body) {
        return new MailMessage(id, "conversation", OffsetDateTime.now().minusHours(1), new MailText(subject, body));
    }

    /** A deal on a load offer from hans@danube.test, with this target price. */
    private int dealAt(String target) {
        fleet.saveLoad(null, null, new LoadDetails("Acme", true, "Ruse, BG", "Vienna, AT", null, null, LoadStatus.OPEN, null), "Ivan");
        fleet.saveTruck(null, null, new TruckDetails("RS1", null, "Ruse, BG", null, null, TruckStatus.FREE, null), "Ivan");
        matches.addPasted(new OfferDetails(Board.OTHER, OfferKind.LOAD, "Danube", "Ruse, BG", "Vienna, AT", null, null, null,
                "Hans", null, "hans@danube.test", null));
        var offer = offers.findAvailable(LocalDate.now()).stream()
                .filter(o -> "Danube".equals(o.getDetails().company())).findFirst().orElseThrow();
        int truck = fleet.trucks().stream().filter(t -> "RS1".equals(t.getDetails().plate())).findFirst().orElseThrow().getId();
        int deal = deals.start(ivan, offer.getId(), truck, null).getId();
        deals.setTarget("oid-boss", deal, new BigDecimal(target));
        return deal;
    }

    private int todoOf(String oid) {
        return sql.queryForObject("select t.id from todos t join emails e on e.id = t.email_id join users u on u.id = e.user_id "
                + "where u.entra_oid = ?", Integer.class, oid);
    }

    private int idOf(String oid) {
        return userRepository.findByEntraOid(oid).orElseThrow().getId();
    }

    private static String owner(String page) {
        return page.equals("/app-manager") ? "oid-admin" : null;
    }

    private String open(String oid, String page) throws Exception {
        return web.perform(get(page).with(user(oid))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    /** 62615533 is the result if the page ran the text as a template. */
    private static void assertHarmless(String attack, String page, String html) {
        assertThat(html).as(page).doesNotContain(attack).doesNotContain("62615533");
    }

    /** In the thread of the test, because the test transaction belongs to it. */
    private static void quickly(Executable action) {
        Assertions.assertTimeout(Duration.ofSeconds(3), action);
    }

    private static String[] with(String[] extra, String... own) {
        return java.util.stream.Stream.concat(java.util.Arrays.stream(own), java.util.Arrays.stream(extra)).toArray(String[]::new);
    }

    /** A POST as the given user, with the given name and value pairs. */
    private ResultActions call(String oid, String path, String... params) throws Exception {
        var request = post(path).with(user(oid)).with(csrf());
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return web.perform(request);
    }

    private static RequestPostProcessor user(String oid) {
        return oidcLogin().idToken(token -> token.subject(oid).claim("name", "Ivan"));
    }
}
