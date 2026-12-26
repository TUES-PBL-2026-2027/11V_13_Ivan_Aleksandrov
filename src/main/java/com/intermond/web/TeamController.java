package com.intermond.web;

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
public class TeamController {

    private final TeamService team;

    public TeamController(TeamService team) {
        this.team = team;
    }

    @GetMapping("/team")
    public String page(Model model) {
        model.addAttribute("users", team.all());
        model.addAttribute("tolerance", team.tolerance());
        return "team";
    }

    @PostMapping("/team/{id}/manager")
    public String manager(@AuthenticationPrincipal OidcUser user, @PathVariable int id,
            @RequestParam boolean manager) {
        team.setManager(user.getName(), id, manager);
        return "redirect:/team";
    }

    @PostMapping("/team/tolerance")
    public String tolerance(@AuthenticationPrincipal OidcUser user, @RequestParam int percent) {
        team.setTolerance(user.getName(), percent);
        return "redirect:/team";
    }
}
