package com.intermond.web;

import com.intermond.domain.Email;
import com.intermond.service.CompanyService;
import com.intermond.service.ConfirmationForm;
import com.intermond.service.ConfirmationService;
import com.intermond.service.InboxService;
import com.intermond.service.MailSyncService;
import com.intermond.service.SyncCoordinator;
import com.intermond.service.SyncCoordinator.Type;
import com.intermond.service.TodoService;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

/** The Mail tab and its dialogs. Email ids travel as parameters, since they may contain slashes. */
@Controller
public class MailController {

    private static final int PAGE_SIZE = MailSyncService.PAGE_SIZE;
    /** Every email read is analysed by the paid model, so the list has an end. */
    private static final int MAX_EMAILS = 100;

    private final InboxService inbox;
    private final ConfirmationService confirmations;
    private final CompanyService companies;
    private final SyncCoordinator syncs;
    private final TodoService todos;

    public MailController(InboxService inbox, ConfirmationService confirmations, CompanyService companies,
            SyncCoordinator syncs, TodoService todos) {
        this.inbox = inbox;
        this.confirmations = confirmations;
        this.companies = companies;
        this.syncs = syncs;
        this.todos = todos;
    }

    @GetMapping("/")
    public String list(@AuthenticationPrincipal OidcUser user,
            @RequestParam(defaultValue = "" + PAGE_SIZE) int count, Model model) {
        int shown = clamp(count, PAGE_SIZE, MAX_EMAILS);
        // Asked before reading the list, so a sync that ends in between cannot leave a stale page without refresh.
        model.addAttribute("syncing", syncs.isRunning(Type.MAIL, user.getName()));
        model.addAttribute("syncFailed", syncs.hasFailed(Type.MAIL, user.getName()));
        model.addAttribute("mails", inbox.latest(user.getName(), shown));
        model.addAttribute("todos", todos.open(user.getName()));
        model.addAttribute("count", shown);
        model.addAttribute("canLoadMore", shown < MAX_EMAILS);
        return "mail";
    }

    /** Reads the next page of older emails. Those already analysed cost nothing. */
    @PostMapping("/more")
    public String more(@AuthenticationPrincipal OidcUser user, @RequestParam int count) {
        int wanted = clamp(count, 0, MAX_EMAILS - PAGE_SIZE) + PAGE_SIZE;
        syncs.requestMailSync(user.getName(), wanted);
        return "redirect:/?count=" + wanted + "#more";
    }

    @GetMapping("/mail")
    public String open(@AuthenticationPrincipal OidcUser user, @RequestParam String id, Model model) {
        Email email = confirmations.email(user.getName(), id);
        Map<String, Object> values = confirmations.values(email);
        model.addAttribute("email", email);
        model.addAttribute("conversation", inbox.open(user.getName(), id));
        model.addAttribute("values", values);
        model.addAttribute("newCompany", !companies.isKnown((String) values.getOrDefault("company", "")));
        return "mail_view";
    }

    @PostMapping("/confirm")
    public String confirm(@AuthenticationPrincipal OidcUser user, @RequestParam String mailId,
            @Valid ConfirmationForm form) {
        confirmations.confirm(user.getName(), mailId, form);
        return "saved";
    }

    @GetMapping("/pending")
    public String pending(@AuthenticationPrincipal OidcUser user, Model model) {
        model.addAttribute("mails", confirmations.pendingEmails(user.getName()));
        return "pending";
    }

    /** Called when the confirmation dialog is closed without OK. */
    @PostMapping("/pending")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void keepForLater(@AuthenticationPrincipal OidcUser user, @RequestParam String mailId,
            @RequestParam Map<String, String> form) {
        form.keySet().removeAll(Set.of("mailId", "_csrf"));
        confirmations.keepForLater(user.getName(), mailId, form);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(value, max));
    }
}
