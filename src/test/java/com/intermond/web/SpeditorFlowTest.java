package com.intermond.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.intermond.TestcontainersConfiguration;
import com.intermond.domain.Board;
import com.intermond.domain.DealStatus;
import com.intermond.domain.Find;
import com.intermond.domain.FleetChange;
import com.intermond.domain.LoadDetails;
import com.intermond.domain.LoadStatus;
import com.intermond.domain.OfferDetails;
import com.intermond.domain.OfferKind;
import com.intermond.domain.PriceSuggestion;
import com.intermond.domain.Role;
import com.intermond.domain.TruckDetails;
import com.intermond.domain.TruckStatus;
import com.intermond.port.AiAnalyzer;
import com.intermond.port.DriveClient;
import com.intermond.port.MailClient;
import com.intermond.port.MailNotSentException;
import com.intermond.port.NotSignedInException;
import com.intermond.repository.FindRepository;
import com.intermond.repository.OfferRepository;
import com.intermond.repository.UserRepository;
import com.intermond.service.DealService;
import com.intermond.service.FleetService;
import com.intermond.service.MatchService;
import com.intermond.service.OfferScout;
import com.intermond.service.SyncCoordinator;
import com.intermond.service.UserService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

/** From an offer to an agreed deal: real pages and database; only Microsoft and Claude are faked. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = {"CLIENT_ID=test-client", "CLIENT_SECRET=test-secret", "TENANT_ID=test-tenant",
        "ANTHROPIC_API_KEY=test-key", "GRAPH_CLIENT_STATE=shared-secret"})
@AutoConfigureMockMvc
@Transactional
class SpeditorFlowTest {

    private static final LocalDate SOON = LocalDate.now().plusDays(9);
    private static final String DANUBE = "Danube Trade";
    private static final String GABROVO = "Gabrovo Trans";
    private static final String TOO_FAR = "800 EUR is too far from the target price.";
    private static final String NOT_CLIENT_ADMIN = "Only a client-admin can do this.";
    private static final String NOT_APP_MANAGER = "Only an app-manager can do this.";

    /** A load offer from a board: we earn money, so the price must not drop far below our target. */
    private static final OfferDetails DANUBE_LOAD = new OfferDetails(Board.TRANS_EU, OfferKind.LOAD, DANUBE, "Ruse, BG",
            "Vienna, AT", null, new BigDecimal("10000"), new BigDecimal("1000"), "Hans Bauer", "+43 1 555 0100",
            "hans@danube-trade.test", null);
    /** A truck offer from a board: a carrier we pay, so the price must not rise far above our target. */
    private static final OfferDetails GABROVO_TRUCK = new OfferDetails(Board.TIMOCOM, OfferKind.TRUCK, GABROVO,
            "Gabrovo, BG", null, SOON, new BigDecimal("24000"), new BigDecimal("700"), "Petar",
            "+359 2 000 0002", "p@trans.test", null);

    @Autowired
    private MockMvc web;
    @Autowired
    private UserService users;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private OfferRepository offers;
    @Autowired
    private FleetService fleet;
    @Autowired
    private MatchService matches;
    @Autowired
    private DealService deals;
    @Autowired
    private FindRepository finds;
    @MockitoBean
    private MailClient mailbox;
    @MockitoBean
    private DriveClient drive;
    @MockitoBean
    private AiAnalyzer analyzer;
    @MockitoBean
    private OfferScout scout;
    /** Its background thread could not see the data of this test's transaction. */
    @MockitoBean
    private SyncCoordinator syncs;

    private int truckId;
    private int loadId;
    private int ivanId;

    @BeforeEach
    void managerAndSpeditorWithOneFreeTruckAndOneContractLoad() {
        users.recordSignIn("oid-admin", "Anna");
        users.recordSignIn("oid-boss", "Maria");
        users.recordSignIn("oid-ivan", "Ivan");
        userRepository.findByEntraOid("oid-boss").orElseThrow().setRole(Role.CLIENT_ADMIN);
        ivanId = userRepository.findByEntraOid("oid-ivan").orElseThrow().getId();

        fleet.saveTruck(null, null, new TruckDetails("RS1111AA", "Van", "Ruse, BG", null,
                new BigDecimal("24000"), TruckStatus.FREE, null), "Ivan");
        fleet.saveLoad(null, null, new LoadDetails("Skopje Logistics", true, "Gabrovo, BG", "Skopje, MK",
                SOON.plusDays(1), new BigDecimal("20000"), LoadStatus.OPEN, null), "Ivan");
        truckId = fleet.trucks().stream().filter(truck -> "RS1111AA".equals(truck.getDetails().plate())).findFirst()
                .orElseThrow().getId();
        loadId = fleet.loads().stream().filter(load -> "Skopje Logistics".equals(load.getDetails().client()))
                .findFirst().orElseThrow().getId();
        fleet.setTarget("oid-boss", loadId, new BigDecimal("700"));
    }

    @Test
    void contactIsHiddenInTheList_andShownOnTheDealAfterOk() throws Exception {
        int offer = pasteDanubeLoad();

        web.perform(get("/speditor").with(user("oid-ivan"))).andExpect(status().isOk())
                .andExpect(content().string(containsString(DANUBE)))
                .andExpect(content().string(not(containsString("hans@danube-trade.test"))))
                .andExpect(content().string(not(containsString("+43 1 555 0100"))));

        int deal = okWithTruck(offer);
        web.perform(get("/speditor/deal/" + deal).with(user("oid-ivan"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("hans@danube-trade.test")))
                .andExpect(content().string(containsString("+43 1 555 0100")))
                .andExpect(content().string(containsString("You offer 1000 EUR.")));
    }

    @Test
    void emailWithoutPriceIsSentAtOnce_andAPriceWaitsForTheClientAdminsTarget() throws Exception {
        int deal = okWithTruck(pasteDanubeLoad());

        call("oid-ivan", "/speditor/deal/" + deal + "/send", "text", "Is the truck still free on Monday?")
                .andExpect(redirectedUrl("/speditor/deal/" + deal));

        call("oid-ivan", "/speditor/deal/" + deal + "/send", "text", "You ask for 1000 EUR.")
                .andExpect(flash().attribute("notice", "A client-admin must set the target price first."))
                .andExpect(flash().attribute("text", "You ask for 1000 EUR."));
        call("oid-ivan", "/speditor/deal/" + deal + "/target", "price", "1000")
                .andExpect(flash().attribute("notice", NOT_CLIENT_ADMIN));
        call("oid-boss", "/speditor/deal/" + deal + "/target", "price", "1000")
                .andExpect(redirectedUrl("/speditor/deal/" + deal));

        call("oid-ivan", "/speditor/deal/" + deal + "/send", "text", "Only 800 EUR is possible.")
                .andExpect(flash().attribute("notice", TOO_FAR));
        call("oid-ivan", "/speditor/deal/" + deal + "/send", "text", "You ask for 1000 EUR.")
                .andExpect(redirectedUrl("/speditor/deal/" + deal));
        call("oid-ivan", "/speditor/deal/" + deal + "/send", "text", "You ask for 1000 EUR.")
                .andExpect(flash().attribute("notice", "This email was already sent."));

        verify(mailbox, times(2)).send(eq("oid-ivan"), eq("hans@danube-trade.test"), any(), any());
    }

    @Test
    void agreedPriceTooFar_waitsForAClientAdmin_andThenMakesTheTruckBusyAndTheLoadAssigned() throws Exception {
        int deal = okWithTruck(pasteDanubeLoad());
        call("oid-boss", "/speditor/deal/" + deal + "/target", "price", "1000")
                .andExpect(redirectedUrl("/speditor/deal/" + deal));

        call("oid-ivan", "/speditor/deal/" + deal + "/price", "price", "800")
                .andExpect(redirectedUrl("/speditor/deal/" + deal));
        assertThat(deals.find(deal).getStatus()).isEqualTo(DealStatus.PRICE_CHECK);
        assertThat(fleet.truck(truckId).getDetails().status()).isEqualTo(TruckStatus.FREE);

        call("oid-ivan", "/speditor/deal/" + deal + "/approve")
                .andExpect(flash().attribute("notice", NOT_CLIENT_ADMIN));
        call("oid-boss", "/speditor/deal/" + deal + "/approve")
                .andExpect(redirectedUrl("/speditor/deal/" + deal));

        assertThat(deals.find(deal).getStatus()).isEqualTo(DealStatus.AGREED);
        assertThat(fleet.truck(truckId).getDetails().status()).isEqualTo(TruckStatus.BUSY);
        assertThat(fleet.loads()).anySatisfy(load -> {
            assertThat(load.getDetails().client()).isEqualTo(DANUBE);
            assertThat(load.getDetails().status()).isEqualTo(LoadStatus.ASSIGNED);
        });
    }

    @Test
    void truckOffer_forAContractLoad_agreedWithinTolerance_assignsTheLoad() throws Exception {
        int deal = okWithLoad(pasteGabrovoTruck());

        call("oid-ivan", "/speditor/deal/" + deal + "/price", "price", "720")
                .andExpect(redirectedUrl("/speditor/deal/" + deal));

        assertThat(deals.find(deal).getStatus()).isEqualTo(DealStatus.AGREED);
        assertThat(fleet.load(loadId).getDetails().status()).isEqualTo(LoadStatus.ASSIGNED);
        assertThat(fleet.truck(truckId).getDetails().status()).isEqualTo(TruckStatus.FREE);
    }

    @Test
    void truckOffer_agreedTooFar_isRejectedByTheClientAdmin_andTheLoadStaysOpen() throws Exception {
        int deal = okWithLoad(pasteGabrovoTruck());

        call("oid-ivan", "/speditor/deal/" + deal + "/price", "price", "800")
                .andExpect(redirectedUrl("/speditor/deal/" + deal));
        assertThat(deals.find(deal).getStatus()).isEqualTo(DealStatus.PRICE_CHECK);

        call("oid-boss", "/speditor/deal/" + deal + "/reject").andExpect(redirectedUrl("/speditor/deal/" + deal));

        assertThat(deals.find(deal).getStatus()).isEqualTo(DealStatus.OPEN);
        assertThat(fleet.load(loadId).getDetails().status()).isEqualTo(LoadStatus.OPEN);
    }

    @Test
    void droppedDeal_goesBackToTheList() throws Exception {
        int deal = okWithTruck(pasteDanubeLoad());

        call("oid-ivan", "/speditor/deal/" + deal + "/drop").andExpect(redirectedUrl("/speditor"));

        assertThat(deals.find(deal).getStatus()).isEqualTo(DealStatus.DROPPED);
    }

    @Test
    void employeesAndClientAdmins_cannotOpenTheAppManagerMenuOrGiveRoles_appManagerCan() throws Exception {
        call("oid-ivan", "/fleet/load/" + loadId + "/target", "price", "900")
                .andExpect(flash().attribute("notice", NOT_CLIENT_ADMIN));
        call("oid-ivan", "/team/tolerance", "percent", "10")
                .andExpect(flash().attribute("notice", NOT_CLIENT_ADMIN));
        web.perform(get("/app-manager").with(user("oid-ivan"))).andExpect(flash().attribute("notice", NOT_APP_MANAGER));
        web.perform(get("/app-manager").with(user("oid-boss"))).andExpect(flash().attribute("notice", NOT_APP_MANAGER));
        call("oid-boss", "/app-manager/" + ivanId + "/role", "role", "CLIENT_ADMIN")
                .andExpect(flash().attribute("notice", NOT_APP_MANAGER));
        call("oid-ivan", "/app-manager/" + ivanId + "/role", "role", "CLIENT_ADMIN")
                .andExpect(flash().attribute("notice", NOT_APP_MANAGER));
        assertThat(users.has("oid-ivan", Role.CLIENT_ADMIN)).isFalse();

        web.perform(get("/app-manager").with(user("oid-admin"))).andExpect(status().isOk())
                .andExpect(view().name("app_manager"))
                .andExpect(content().string(containsString("Ivan")))
                .andExpect(content().string(containsString("Maria")));
        call("oid-admin", "/app-manager/" + ivanId + "/role", "role", "CLIENT_ADMIN")
                .andExpect(redirectedUrl("/app-manager"));
        assertThat(users.has("oid-ivan", Role.CLIENT_ADMIN)).isTrue();
    }

    @Test
    void oldFleetForm_isRefused() throws Exception {
        web.perform(post("/fleet/load").param("id", String.valueOf(loadId)).param("version", "7")
                        .param("client", "Skopje Logistics").param("contract", "true").param("origin", "Gabrovo, BG")
                        .param("destination", "Skopje, MK").param("status", "OPEN").with(user("oid-ivan")).with(csrf()))
                .andExpect(view().name("load_form")).andExpect(model().attribute("notice",
                        "Someone changed this at the same time. Open it again to see the change."));
        assertThat(fleet.load(loadId).getDetails().weightKg()).isEqualByComparingTo("20000");
    }

    @Test
    void fleetForm_savesAnEntry_aDuplicatePlateIsRefused_andAiOnlyFillsTheForm() throws Exception {
        int loadsBefore = fleet.loads().size();
        web.perform(post("/fleet/load").param("client", "Vienna Trade").param("contract", "true")
                        .param("origin", "Ruse, BG").param("destination", "Vienna, AT").param("status", "OPEN")
                        .with(user("oid-ivan")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertThat(fleet.loads()).hasSize(loadsBefore + 1);

        web.perform(post("/fleet/truck").param("plate", "rs 1111 aa").param("location", "Plovdiv, BG")
                        .param("status", "FREE").with(user("oid-ivan")).with(csrf()))
                .andExpect(model().attribute("notice", "Another truck has this plate."))
                .andExpect(content().string(containsString("value=\"rs 1111 aa\"")));
        assertThat(fleet.trucks()).hasSize(1);

        when(analyzer.readFleetChange(any(), any(), any())).thenReturn(new FleetChange(OfferKind.LOAD, null,
                new LoadDetails("Graz Parts", true, "Ruse, BG", "Graz, AT", null, null, LoadStatus.OPEN, null), null));
        web.perform(post("/fleet/ai").param("text", "Load from Ruse to Graz").with(user("oid-ivan")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"Graz Parts\"")));
        assertThat(fleet.loads()).hasSize(loadsBefore + 1);
    }

    @Test
    void aPastedAd_isReadByTheAi_shownAsAForm_andSaved() throws Exception {
        when(analyzer.readOffer(any(), any())).thenReturn(GABROVO_TRUCK);

        web.perform(post("/speditor/ad").param("text", "Truck 24 t free in Gabrovo from 4 Jan")
                        .with(user("oid-ivan")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("offer_form"))
                .andExpect(content().string(containsString("value=\"" + GABROVO + "\"")));

        web.perform(post("/speditor/offer").param("board", "TIMOCOM").param("kind", "TRUCK")
                        .param("company", GABROVO).param("origin", "Gabrovo, BG").param("availableOn", SOON.toString())
                        .param("weightKg", "24000").param("price", "700").param("contactName", "Petar")
                        .param("phone", "+359 2 000 0002").param("email", "p@trans.test")
                        .with(user("oid-ivan")).with(csrf()))
                .andExpect(status().is3xxRedirection());

        assertThat(offers.findAvailable(LocalDate.now())).anySatisfy(offer ->
                assertThat(offer.getDetails().company()).isEqualTo(GABROVO));
    }

    @Test
    void suggestedPrice_isShownToTheClientAdminOnly() throws Exception {
        int deal = okWithTruck(pasteDanubeLoad());
        var offer = deals.find(deal).getOffer();
        Find find = new Find(offer, fleet.truck(truckId), null);
        find.judge(true, "Good price per km.");
        find.price(new PriceSuggestion(new BigDecimal("1480"), new BigDecimal("1350"), new BigDecimal("1600"), 6),
                "Six similar offers paid about 1.2 EUR/km.", LocalDate.now());
        finds.save(find);

        web.perform(get("/speditor/deal/" + deal).with(user("oid-boss"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Suggested: 1480 EUR")));
        web.perform(get("/speditor/deal/" + deal).with(user("oid-ivan"))).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Suggested:"))));
    }

    @Test
    void failedSend_isExplained_andTheTextIsKept() throws Exception {
        int deal = okWithTruck(pasteDanubeLoad());
        doThrow(new MailNotSentException(null)).when(mailbox).send(any(), any(), any(), any());

        call("oid-ivan", "/speditor/deal/" + deal + "/send", "text", "Is it free?")
                .andExpect(flash().attribute("notice", "Outlook did not send the email. Try again later."))
                .andExpect(flash().attribute("text", "Is it free?"));
    }

    @Test
    void lostMicrosoftSignIn_asksToSignInAgain() throws Exception {
        int deal = okWithTruck(pasteDanubeLoad());
        doThrow(new NotSignedInException(null)).when(mailbox).send(any(), any(), any(), any());

        call("oid-ivan", "/speditor/deal/" + deal + "/send", "text", "Is it free?")
                .andExpect(flash().attribute("notice", "Sign out and in again, then send."));
    }

    private int pasteDanubeLoad() {
        return pasted(DANUBE_LOAD);
    }

    private int pasteGabrovoTruck() {
        return pasted(GABROVO_TRUCK);
    }

    private int pasted(OfferDetails details) {
        assertThat(matches.addPasted(details)).isTrue();
        return offers.findAvailable(LocalDate.now()).stream()
                .filter(offer -> details.company().equals(offer.getDetails().company())).findFirst().orElseThrow()
                .getId();
    }

    private int okWithTruck(int offerId) throws Exception {
        return ok(offerId, "truckId", truckId);
    }

    private int okWithLoad(int offerId) throws Exception {
        return ok(offerId, "loadId", loadId);
    }

    private int ok(int offerId, String name, int value) throws Exception {
        String next = call("oid-ivan", "/speditor/offer/" + offerId + "/ok", name, String.valueOf(value))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(next).startsWith("/speditor/deal/");
        return Integer.parseInt(next.substring(next.lastIndexOf('/') + 1));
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
