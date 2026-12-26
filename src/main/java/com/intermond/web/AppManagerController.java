package com.intermond.web;

import com.intermond.domain.Role;
import com.intermond.service.TeamService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class AppManagerController {

    private final TeamService team;

    public AppManagerController(TeamService team) {
        this.team = team;
    }

    @GetMapping("/app-manager")
    public String page(@AuthenticationPrincipal OidcUser user, Model model) {
        model.addAttribute("users", team.accounts(user.getName()));
        model.addAttribute("roles", Role.values());
        model.addAttribute("me", user.getName());
        return "app_manager";
    }

    @PostMapping("/app-manager/{id}/role")
    public String role(@AuthenticationPrincipal OidcUser user, @PathVariable int id, @RequestParam Role role) {
        team.setRole(user.getName(), id, role);
        return "redirect:/app-manager";
    }
}
