package com.intermond.web;

import com.intermond.port.MailNotSentException;
import com.intermond.port.NotSignedInException;
import com.intermond.service.DealService;
import com.intermond.service.PriceAgent;
import com.intermond.service.RefusedException;
import com.intermond.service.TeamService;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class DealController {

    private final DealService deals;
    private final TeamService team;
    private final PriceAgent prices;

    public DealController(DealService deals, TeamService team, PriceAgent prices) {
        this.deals = deals;
        this.team = team;
        this.prices = prices;
    }

    @GetMapping("/speditor/deal/{id}")
    public String page(@PathVariable int id, Model model) {
        var deal = deals.find(id);
        model.addAttribute("deal", deal);
        model.addAttribute("advice", prices.forDeal(deal).orElse(null));
        model.addAttribute("tolerance", team.tolerance());
        return "deal";
    }

    @PostMapping("/speditor/deal/{id}/send")
    public String send(@AuthenticationPrincipal OidcUser user, @PathVariable int id,
            @RequestParam @Size(max = 10_000) String text, RedirectAttributes flash) {
        String problem = attempt(() -> deals.send(user.getName(), id, text));
        if (problem == null) {
            flash.addFlashAttribute("notice", "Email sent.");
        } else {
            flash.addFlashAttribute("notice", problem);
            flash.addFlashAttribute("text", text);
        }
        return "redirect:/speditor/deal/" + id;
    }

    @PostMapping("/speditor/deal/{id}/price")
    public String agree(@PathVariable int id, @RequestParam @Positive @Digits(integer = 10, fraction = 2) BigDecimal price,
            RedirectAttributes flash) {
        return act(id, flash, () -> deals.agree(id, price));
    }

    @PostMapping("/speditor/deal/{id}/target")
    public String target(@AuthenticationPrincipal OidcUser user, @PathVariable int id,
            @RequestParam @Positive @Digits(integer = 10, fraction = 2) BigDecimal price, RedirectAttributes flash) {
        return act(id, flash, () -> deals.setTarget(user.getName(), id, price));
    }

    @PostMapping("/speditor/deal/{id}/approve")
    public String approve(@AuthenticationPrincipal OidcUser user, @PathVariable int id, RedirectAttributes flash) {
        return act(id, flash, () -> deals.approve(user.getName(), id));
    }

    @PostMapping("/speditor/deal/{id}/reject")
    public String reject(@AuthenticationPrincipal OidcUser user, @PathVariable int id, RedirectAttributes flash) {
        return act(id, flash, () -> deals.reject(user.getName(), id));
    }

    @PostMapping("/speditor/deal/{id}/drop")
    public String drop(@PathVariable int id) {
        deals.drop(id);
        return "redirect:/speditor";
    }

    private String act(int id, RedirectAttributes flash, Runnable action) {
        String problem = attempt(action);
        if (problem != null) {
            flash.addFlashAttribute("notice", problem);
        }
        return "redirect:/speditor/deal/" + id;
    }

    /** Returns what to tell the user when the action was refused, or null when it worked. */
    private static String attempt(Runnable action) {
        try {
            action.run();
            return null;
        } catch (RefusedException e) {
            return e.getMessage();
        } catch (MailNotSentException e) {
            return "Outlook did not send the email. Try again later.";
        } catch (NotSignedInException e) {
            return "Sign out and in again, then send.";
        }
    }
}
