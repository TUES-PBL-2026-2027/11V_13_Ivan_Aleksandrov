package com.intermond.web;

import com.intermond.service.CompanyService;
import com.intermond.service.ConfirmationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Supplies what the frame around every tab shows: the user, our company and the pending count. */
@ControllerAdvice
public class FrameAdvice {

    private final CompanyService companies;
    private final ConfirmationService confirmations;

    public FrameAdvice(CompanyService companies, ConfirmationService confirmations) {
        this.companies = companies;
        this.confirmations = confirmations;
    }

    @ModelAttribute
    void frame(@AuthenticationPrincipal OidcUser user, Model model) {
        if (user == null) {
            return; // the login page has no frame
        }
        model.addAttribute("userName", SignInSuccessHandler.displayName(user));
        model.addAttribute("ourCompany", companies.ourCompany().orElse(null));
        model.addAttribute("pendingCount", confirmations.pendingCount(user.getName()));
    }
}
