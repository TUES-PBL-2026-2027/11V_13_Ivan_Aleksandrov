package com.intermond.web;

import com.intermond.domain.Role;
import com.intermond.service.CompanyService;
import com.intermond.service.ConfirmationService;
import com.intermond.service.UserService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Supplies what the frame around every tab shows: the user, our company, the pending count and the roles. */
@ControllerAdvice
public class FrameAdvice {

    private final CompanyService companies;
    private final ConfirmationService confirmations;
    private final UserService users;

    public FrameAdvice(CompanyService companies, ConfirmationService confirmations, UserService users) {
        this.companies = companies;
        this.confirmations = confirmations;
        this.users = users;
    }

    @ModelAttribute
    void frame(@AuthenticationPrincipal OidcUser user, Model model) {
        if (user == null) {
            return; // the login page has no frame
        }
        model.addAttribute("userName", SignInSuccessHandler.displayName(user));
        model.addAttribute("ourCompany", companies.ourCompany().orElse(null));
        model.addAttribute("pendingCount", confirmations.pendingCount(user.getName()));
        model.addAttribute("clientAdmin", users.has(user.getName(), Role.CLIENT_ADMIN));
        model.addAttribute("appManager", users.has(user.getName(), Role.APP_MANAGER));
    }
}
