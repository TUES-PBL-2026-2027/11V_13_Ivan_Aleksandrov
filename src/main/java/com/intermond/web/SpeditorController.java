package com.intermond.web;

import com.intermond.domain.Board;
import com.intermond.domain.Deal;
import com.intermond.domain.OfferDetails;
import com.intermond.service.AssistantService;
import com.intermond.service.DealService;
import com.intermond.service.MatchService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class SpeditorController {

    private static final String NOT_AMONG_BEST =
            "Saved, but it is not among the best offers for any free truck or open load.";
    private static final String CHECK_AD = "Check the fields. The company and the origin are needed, and numbers cannot be negative.";

    private final MatchService matches;
    private final DealService deals;
    private final AssistantService assistant;

    public SpeditorController(MatchService matches, DealService deals, AssistantService assistant) {
        this.matches = matches;
        this.deals = deals;
        this.assistant = assistant;
    }

    @GetMapping("/speditor")
    public String page(Model model) {
        model.addAttribute("matches", matches.matches());
        model.addAttribute("deals", deals.active());
        return "speditor";
    }

    @PostMapping("/speditor/search")
    public String search() {
        matches.refresh();
        return "redirect:/speditor";
    }

    @PostMapping("/speditor/ad")
    public String readAd(@AuthenticationPrincipal OidcUser user,
            @RequestParam @NotBlank @Size(max = 10_000) String text, Model model) {
        model.addAttribute("offer", assistant.readAd(user.getName(), text));
        model.addAttribute("boards", Board.values());
        return "offer_form";
    }

    @PostMapping("/speditor/offer")
    public String saveOffer(@ModelAttribute("offer") @Valid OfferDetails offer, BindingResult result, Model model,
            RedirectAttributes flash) {
        if (result.hasErrors()) {
            model.addAttribute("boards", Board.values());
            model.addAttribute("notice", CHECK_AD);
            return "offer_form";
        }
        if (!matches.addPasted(offer)) {
            flash.addFlashAttribute("notice", NOT_AMONG_BEST);
        }
        return "redirect:/speditor";
    }

    @PostMapping("/speditor/offer/{id}/dismiss")
    public String dismiss(@PathVariable int id) {
        matches.dismiss(id);
        return "redirect:/speditor";
    }

    @PostMapping("/speditor/offer/{id}/ok")
    public String ok(@AuthenticationPrincipal OidcUser user, @PathVariable int id,
            @RequestParam(required = false) Integer truckId, @RequestParam(required = false) Integer loadId) {
        Deal deal = deals.start(user.getName(), id, truckId, loadId);
        return "redirect:/speditor/deal/" + deal.getId();
    }
}
