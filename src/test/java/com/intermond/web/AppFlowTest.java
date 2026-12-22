package com.intermond.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intermond.TestcontainersConfiguration;
import com.intermond.domain.DriveChanges;
import com.intermond.domain.DriveItem;
import com.intermond.domain.FileSummary;
import com.intermond.domain.LoadData;
import com.intermond.domain.MailKind;
import com.intermond.domain.MailMessage;
import com.intermond.domain.MailRank;
import com.intermond.domain.MailText;
import com.intermond.port.AiAnalyzer;
import com.intermond.port.AiException;
import com.intermond.port.DriveClient;
import com.intermond.port.MailClient;
import com.intermond.port.NotSignedInException;
import com.intermond.service.FileSyncService;
import com.intermond.service.MailSyncService;
import com.intermond.service.SyncCoordinator;
import com.intermond.service.SyncCoordinator.Type;
import com.intermond.service.UserService;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpClientErrorException;

/** The tabs from sync to saved data: real pages, security and database; only Microsoft and Claude are faked. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = {"CLIENT_ID=test-client", "CLIENT_SECRET=test-secret", "TENANT_ID=test-tenant",
        "ANTHROPIC_API_KEY=test-key", "GRAPH_CLIENT_STATE=shared-secret"})
@AutoConfigureMockMvc
@Transactional
class AppFlowTest {

    private static final String ID = "AAMk/a+b=";

    @Autowired
    private MockMvc web;
    @Autowired
    private MailSyncService mailSync;
    @Autowired
    private FileSyncService fileSync;
    @Autowired
    private UserService users;
    @Autowired
    private JdbcTemplate sql;
    @MockitoBean
    private MailClient mailbox;
    @MockitoBean
    private DriveClient drive;
    @MockitoBean
    private AiAnalyzer analyzer;
    /** Its background thread could not see the data of this test's transaction. */
    @MockitoBean
    private SyncCoordinator syncs;

    @BeforeEach
    void syncOneLoadEmail() {
        MailMessage mail = new MailMessage(ID, "c1", OffsetDateTime.parse("2026-12-22T10:00:00Z"),
                new MailText("Load to Berlin", "<b>1200 kg</b>"));
        when(mailbox.inbox(any(), anyInt())).thenReturn(List.of(mail));
        when(mailbox.message("oid-ivan", ID)).thenReturn(mail);
        when(mailbox.replies("oid-ivan", "c1")).thenReturn(List.of(new MailMessage("r1", "c1",
                OffsetDateTime.parse("2026-12-22T11:30:00Z"), new MailText("Re", "We can do it"))));
        when(analyzer.classify(any(), any())).thenReturn(MailKind.LOAD);
        when(analyzer.extractLoad(any(), any()))
                .thenReturn(new LoadData("Acme", "Sofia", "Berlin", new BigDecimal("1200")));
        when(analyzer.rank(any())).thenReturn(List.of(new MailRank(0, 1, "due today")));
        users.recordSignIn("oid-ivan", "Ivan");
        users.recordSignIn("oid-other", "Other");
        mailSync.sync("oid-ivan", 10);
    }

    @Test
    void inbox_listsAnalysedEmailsInsideTheFrame() throws Exception {
        web.perform(get("/").with(user("oid-ivan"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Hello, Ivan")))
                .andExpect(content().string(containsString("Load to Berlin")))
                .andExpect(content().string(containsString("/mail?id=AAMk/a%2Bb%3D")))
                .andExpect(content().string(containsString("&lt;b&gt;1200 kg")))
                .andExpect(content().string(containsString("/static/app.js")))
                .andExpect(content().string(containsString("name=\"_csrf\"")));
        web.perform(get("/").with(user("oid-other")))
                .andExpect(content().string(not(containsString("Load to Berlin"))));
    }

    @Test
    void everyFullPage_showsItsContentOnce() throws Exception {
        String page = web.perform(get("/").with(user("oid-ivan"))).andReturn().getResponse().getContentAsString();

        assertThat(page).containsOnlyOnce("Hello, Ivan").containsOnlyOnce("Latest Outlook messages")
                .containsOnlyOnce("id=\"main-dialog\"").containsOnlyOnce("id=\"chat\"").containsOnlyOnce("</html>").startsWith("<!doctype html>");
    }

    @Test
    void loadMore_readsOlderEmailsAndShowsALongerList() throws Exception {
        web.perform(post("/more").param("count", "10").with(user("oid-ivan")).with(csrf()))
                .andExpect(redirectedUrl("/?count=20#more"));

        verify(syncs).requestMailSync("oid-ivan", 20);

        web.perform(get("/").with(user("oid-ivan")))
                .andExpect(content().string(containsString("Load more emails")));
        when(syncs.isRunning(Type.MAIL, "oid-ivan")).thenReturn(true);
        web.perform(get("/").with(user("oid-ivan")))
                .andExpect(content().string(containsString("Reading your emails")))
                .andExpect(content().string(not(containsString("Load more emails"))));
        when(syncs.isRunning(Type.MAIL, "oid-ivan")).thenReturn(false);
        web.perform(get("/").param("count", "100").with(user("oid-ivan")))
                .andExpect(content().string(not(containsString("Load more emails"))));
    }

    @ParameterizedTest
    @CsvSource({"-5, 10", "0, 10", "95, 100", "2147483647, 100"})
    void emailCount_staysBetweenOnePageAndTheMaximum(String count, int wanted) throws Exception {
        web.perform(post("/more").param("count", count).with(user("oid-ivan")).with(csrf()))
                .andExpect(redirectedUrl("/?count=" + wanted + "#more"));
        verify(syncs).requestMailSync("oid-ivan", wanted);

        web.perform(get("/").param("count", count).with(user("oid-ivan")))
                .andExpect(model().attribute("count", allOf(greaterThanOrEqualTo(10), lessThanOrEqualTo(100))));
    }

    @Test
    void missingOrMalformedParameters_areBadRequests() throws Exception {
        for (String address : List.of("/zeron/node", "/mail", "/?count=ten", "/todo/x/draft")) {
            web.perform(get(address).with(user("oid-ivan"))).andExpect(status().isBadRequest());
        }
        for (String address : List.of("/more", "/more?count=ten", "/prompt", "/settings/company", "/pending")) {
            web.perform(post(address).with(user("oid-ivan")).with(csrf())).andExpect(status().isBadRequest());
        }
        verify(syncs, never()).requestMailSync(any(), anyInt());
        verify(analyzer, never()).chat(any());
    }

    @Test
    void todo_isShownDraftedAndDismissed_andDoesNotComeBack() throws Exception {
        Integer id = sql.queryForObject("select id from todos where email_id = ?", Integer.class, ID);
        when(analyzer.draftReply(any(), any())).thenReturn("Dear Acme, <yes>");

        web.perform(get("/").with(user("oid-ivan")))
                .andExpect(content().string(containsString("#1")))
                .andExpect(content().string(containsString("due today")))
                .andExpect(content().string(containsString("/todo/" + id + "/draft")));
        web.perform(get("/todo/" + id + "/draft").with(user("oid-ivan")))
                .andExpect(content().string(containsString("Dear Acme, &lt;yes&gt;")));

        web.perform(post("/todo/" + id + "/done").with(user("oid-other")).with(csrf()))
                .andExpect(status().isNotFound());
        web.perform(post("/todo/" + id + "/dismissed").with(user("oid-ivan")).with(csrf()))
                .andExpect(redirectedUrl("/"));
        mailSync.sync("oid-ivan", 10);
        web.perform(get("/").with(user("oid-ivan")))
                .andExpect(content().string(containsString("Nothing needs a reply")));
    }

    @Test
    void modelFailure_isExplainedInTheDialog() throws Exception {
        Integer id = sql.queryForObject("select id from todos where email_id = ?", Integer.class, ID);
        when(analyzer.draftReply(any(), any())).thenThrow(new AiException("overloaded"));

        web.perform(get("/todo/" + id + "/draft").with(user("oid-ivan")))
                .andExpect(content().string(containsString("The AI did not answer")));
    }

    @Test
    void openedEmail_showsRepliesAndTheValuesToConfirm() throws Exception {
        web.perform(get("/mail").param("id", ID).with(user("oid-ivan"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("We can do it")))
                .andExpect(content().string(containsString("22.12.2026 11:30 UTC")))
                .andExpect(content().string(containsString("value=\"Sofia\"")))
                .andExpect(content().string(containsString("New company, will be registered")))
                .andExpect(content().string(not(containsString("name=\"amount\""))));
    }

    @Test
    void closedDialog_keepsTypedValues_untilConfirmed() throws Exception {
        web.perform(post("/pending").param("mailId", ID).param("company", "Acme Ltd").param("origin", "Varna")
                .with(user("oid-ivan")).with(csrf())).andExpect(status().isNoContent());
        web.perform(post("/pending").param("mailId", ID).param("company", "Acme Ltd").param("origin", "Burgas")
                .with(user("oid-ivan")).with(csrf())).andExpect(status().isNoContent());

        web.perform(get("/pending").with(user("oid-ivan")))
                .andExpect(content().string(containsString("Load to Berlin")));
        web.perform(get("/mail").param("id", ID).with(user("oid-ivan")))
                .andExpect(content().string(containsString("value=\"Burgas\"")));

        web.perform(post("/confirm").param("mailId", ID).param("company", "Acme Ltd").param("newCompany", "Acme Ltd")
                .param("origin", "Burgas").param("destination", "Berlin").param("loadKg", "")
                .with(user("oid-ivan")).with(csrf()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Saved")));

        web.perform(get("/").with(user("oid-ivan")))
                .andExpect(content().string(containsString("Pending (0)")));
        assertThat(sql.queryForMap("select c.name, r.origin, r.load_kg, r.email_id "
                + "from routes r join companies c on c.id = r.company_id"))
                .containsAllEntriesOf(Map.of("name", "Acme Ltd", "origin", "Burgas", "email_id", ID))
                .containsEntry("load_kg", null);

        web.perform(post("/confirm").param("mailId", ID).param("company", "Acme Ltd")
                .with(user("oid-ivan")).with(csrf())).andExpect(status().isOk());
        web.perform(post("/pending").param("mailId", ID).param("company", "Acme Ltd")
                .with(user("oid-ivan")).with(csrf())).andExpect(status().isNoContent());
        web.perform(get("/mail").param("id", ID).with(user("oid-ivan")))
                .andExpect(content().string(containsString("Already confirmed")))
                .andExpect(content().string(not(containsString("data-confirm"))));
        assertThat(sql.queryForObject("select count(*) from routes", Integer.class)).isEqualTo(1);
        assertThat(sql.queryForObject("select count(*) from pending_confirmations", Integer.class)).isZero();
    }

    @Test
    void invalidOrForeignConfirmations_areRejected() throws Exception {
        web.perform(post("/confirm").param("mailId", ID).param("company", "Acme").param("loadKg", "-5")
                .with(user("oid-ivan")).with(csrf())).andExpect(status().isBadRequest());
        web.perform(post("/confirm").param("mailId", ID).param("company", "Acme")
                .with(user("oid-other")).with(csrf())).andExpect(status().isNotFound());
        web.perform(get("/mail").param("id", ID).with(user("oid-other"))).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @CsvSource({"' ', 5", "Acme, five", "Acme, -0.01", "Acme, 1.234", "Acme, 12345678901"})
    void invalidValues_areRejected_andNothingIsStored(String company, String loadKg) throws Exception {
        web.perform(post("/confirm").param("mailId", ID).param("company", company).param("loadKg", loadKg)
                .with(user("oid-ivan")).with(csrf())).andExpect(status().isBadRequest());

        assertThat(sql.queryForObject("select count(*) from companies", Integer.class)).isZero();
    }

    @Test
    void otherUsers_cannotSeeOrChangePendingItemsAndTodos() throws Exception {
        Integer id = sql.queryForObject("select id from todos where email_id = ?", Integer.class, ID);
        web.perform(post("/pending").param("mailId", ID).param("company", "Acme")
                .with(user("oid-ivan")).with(csrf())).andExpect(status().isNoContent());

        web.perform(get("/pending").with(user("oid-other"))).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Load to Berlin"))));
        web.perform(get("/").with(user("oid-other"))).andExpect(model().attribute("pendingCount", 0L));
        web.perform(post("/pending").param("mailId", ID).param("company", "Changed")
                .with(user("oid-other")).with(csrf())).andExpect(status().isNotFound());
        web.perform(post("/todo/" + id + "/dismissed").with(user("oid-other")).with(csrf()))
                .andExpect(status().isNotFound());
        web.perform(get("/todo/" + id + "/draft").with(user("oid-other"))).andExpect(status().isNotFound());

        verify(analyzer, never()).draftReply(any(), any());
        web.perform(get("/").with(user("oid-ivan"))).andExpect(model().attribute("pendingCount", 1L))
                .andExpect(content().string(containsString("due today")));
    }

    @Test
    void lostMicrosoftToken_isExplained() throws Exception {
        when(mailbox.message("oid-ivan", ID)).thenThrow(new NotSignedInException(null));

        web.perform(get("/mail").param("id", ID).with(user("oid-ivan")))
                .andExpect(content().string(containsString("Sign out and in again")));
    }

    @Test
    void emailDeletedInOutlook_isExplained() throws Exception {
        when(mailbox.message("oid-ivan", ID)).thenThrow(
                HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", new HttpHeaders(), null, null));

        web.perform(get("/mail").param("id", ID).with(user("oid-ivan")))
                .andExpect(content().string(containsString("deleted or moved in Outlook")));
    }

    @Test
    void companyName_isSaved_andLoginPageNeedsNoFrame() throws Exception {
        web.perform(post("/settings/company").param("name", " Intermond ").with(user("oid-ivan")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        web.perform(get("/").with(user("oid-ivan")))
                .andExpect(content().string(containsString("Our company: <span>Intermond</span>")));
        web.perform(get("/login")).andExpect(status().isOk());
    }

    /** Outside a test transaction, as in a background thread, so saving across transactions is tested too. */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void files_areSummarisedListedAndRemoved_continuingFromTheSavedPosition() throws Exception {
        try {
            DriveItem file = new DriveItem("f1", "offer.txt", "https://drive.test/f1", 9, OffsetDateTime.now(), false);
            when(drive.changes("oid-ivan", null)).thenReturn(new DriveChanges(List.of(file), "position-1"));
            when(drive.changes("oid-ivan", "position-1")).thenReturn(new DriveChanges(
                    List.of(new DriveItem("f1", null, null, 0, null, true)), "position-2"));
            when(drive.content("oid-ivan", "f1")).thenReturn("text".getBytes());
            when(analyzer.summarizeFile(any(), any())).thenReturn(new FileSummary("contract", "A yearly deal."));

            fileSync.sync("oid-ivan");
            web.perform(get("/files").with(user("oid-ivan"))).andExpect(status().isOk())
                    .andExpect(content().string(containsString("href=\"https://drive.test/f1\"")))
                    .andExpect(content().string(containsString("offer.txt")))
                    .andExpect(content().string(containsString("A yearly deal.")));
            web.perform(get("/files").with(user("oid-other")))
                    .andExpect(content().string(not(containsString("offer.txt"))));

            fileSync.sync("oid-ivan");
            web.perform(get("/files").with(user("oid-ivan")))
                    .andExpect(content().string(containsString("No files loaded yet")));
        } finally {
            sql.update("delete from users");
        }
    }

    @Test
    void syncNow_startsAFileSync_andAFailedOneIsShown() throws Exception {
        web.perform(post("/files/sync").with(user("oid-ivan")).with(csrf())).andExpect(redirectedUrl("/files"));
        verify(syncs).requestFileSync("oid-ivan");

        when(syncs.hasFailed(Type.FILES, "oid-ivan")).thenReturn(true);
        web.perform(get("/files").with(user("oid-ivan")))
                .andExpect(content().string(containsString("The last sync failed")));
    }

    @Test
    void zeron_showsTheMenuAndAReport() throws Exception {
        web.perform(get("/zeron").with(user("oid-ivan"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-node=\"Справки/Счетоводство/Синтетична ОВ\"")))
                .andExpect(content().string(containsString("data-text=\"синтетична ов\"")));
        web.perform(get("/zeron/node").param("path", "Справки/Документи/<b>").with(user("oid-ivan")))
                .andExpect(content().string(containsString("&lt;b&gt;, позиция 5")));
    }

    @Test
    void chat_showsTheAnswerOrTheFailure() throws Exception {
        when(analyzer.chat("hi")).thenReturn("<i>hello</i>").thenThrow(new AiException("overloaded"));

        web.perform(post("/prompt").param("prompt", "hi").with(user("oid-ivan")).with(csrf()))
                .andExpect(content().string(containsString("&lt;i&gt;hello")));
        web.perform(post("/prompt").param("prompt", "hi").with(user("oid-ivan")).with(csrf()))
                .andExpect(content().string(containsString("The AI did not answer")));
        for (String refused : List.of(" ", "x".repeat(10_001))) {
            web.perform(post("/prompt").param("prompt", refused).with(user("oid-ivan")).with(csrf()))
                    .andExpect(status().isBadRequest());
        }
        verify(analyzer, times(2)).chat(any());
    }

    @Test
    void microsoftsAddressCheck_isEchoedAsPlainText_withoutSignIn() throws Exception {
        web.perform(post("/graph/notifications").param("validationToken", "<b>token</b>"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/plain"))
                .andExpect(content().string("<b>token</b>"));
    }

    @Test
    void notification_isAcceptedAndSyncsAfterTheDebounce() throws Exception {
        sql.update("insert into subscriptions (id, user_id, resource, expires_at) "
                + "select 's1', id, 'me/drive/root', now() from users where entra_oid = 'oid-ivan'");

        web.perform(post("/graph/notifications").contentType("application/json")
                        .content("{\"value\":[{\"subscriptionId\":\"s1\",\"clientState\":\"shared-secret\",\"x\":1}]}"))
                .andExpect(status().isAccepted());
        verify(syncs, never()).requestFileSync(any());
        verify(syncs, timeout(10_000)).requestFileSync("oid-ivan");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"{not json | 400", "'' | 400", "[] | 400", "{} | 202", "{\"value\":[]} | 202", "{\"value\":[null]} | 202",
            "{\"value\":[{}]} | 202", "{\"value\":[{\"subscriptionId\":\"s1\",\"clientState\":\"guess\"}]} | 202"})
    void uselessNotifications_causeNoServerError(String body, int status) throws Exception {
        web.perform(post("/graph/notifications").contentType("application/json").content(body))
                .andExpect(status().is(status));
    }

    private static RequestPostProcessor user(String oid) {
        return oidcLogin().idToken(token -> token.subject(oid).claim("name", "Ivan"));
    }
}
