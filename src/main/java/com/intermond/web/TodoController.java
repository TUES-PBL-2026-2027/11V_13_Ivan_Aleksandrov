package com.intermond.web;

import com.intermond.domain.TodoStatus;
import com.intermond.service.RefusedException;
import com.intermond.service.TodoService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

@Controller
public class TodoController {

    private final TodoService todos;

    public TodoController(TodoService todos) {
        this.todos = todos;
    }

    @PostMapping("/todo/{id}/done")
    public String done(@AuthenticationPrincipal OidcUser user, @PathVariable int id) {
        todos.close(user.getName(), id, TodoStatus.DONE);
        return "redirect:/";
    }

    @PostMapping("/todo/{id}/dismissed")
    public String dismiss(@AuthenticationPrincipal OidcUser user, @PathVariable int id) {
        todos.close(user.getName(), id, TodoStatus.DISMISSED);
        return "redirect:/";
    }

    @GetMapping("/todo/{id}/draft")
    public String draft(@AuthenticationPrincipal OidcUser user, @PathVariable int id, Model model) {
        model.addAttribute("text", todos.draftReply(user.getName(), id));
        return "draft";
    }

    /** Shown in the dialog that asked for the draft. */
    @ExceptionHandler(RefusedException.class)
    String refused(RefusedException e, Model model) {
        model.addAttribute("text", e.getMessage());
        return "message";
    }
}
