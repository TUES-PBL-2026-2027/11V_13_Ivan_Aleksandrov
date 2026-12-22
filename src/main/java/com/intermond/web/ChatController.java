package com.intermond.web;

import com.intermond.port.AiException;
import com.intermond.service.ChatService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class ChatController {

    private static final Logger log = LoggerFactory.getLogger(ChatController.class);
    /** In characters, as in the text box. Longer prompts cost too much. */
    private static final int MAX_PROMPT = 10_000;

    private final ChatService chat;

    public ChatController(ChatService chat) {
        this.chat = chat;
    }

    @PostMapping("/prompt")
    public String prompt(@AuthenticationPrincipal OidcUser user,
            @RequestParam @NotBlank @Size(max = MAX_PROMPT) String prompt, Model model) {
        return reply(model, chat.ask(user.getName(), prompt));
    }

    /** Shown in the chat itself, not as a dialog like other AI failures. */
    @ExceptionHandler(AiException.class)
    String noAnswer(AiException e, Model model) {
        log.warn("The model gave no answer", e);
        return reply(model, "The AI did not answer. Try again later.");
    }

    private static String reply(Model model, String text) {
        model.addAttribute("reply", text);
        return "chat_reply";
    }
}
