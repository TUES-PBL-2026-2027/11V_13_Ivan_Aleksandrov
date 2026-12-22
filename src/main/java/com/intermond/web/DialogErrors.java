package com.intermond.web;

import com.intermond.port.AiException;
import com.intermond.port.NotSignedInException;
import com.intermond.service.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

/** Explains failures inside the dialog that asked for them. */
@ControllerAdvice
public class DialogErrors {

    private static final Logger log = LoggerFactory.getLogger(DialogErrors.class);

    @ExceptionHandler(NotSignedInException.class)
    String signInAgain(Model model) {
        return message(model, "Sign out and in again to read this email.");
    }

    @ExceptionHandler(HttpClientErrorException.NotFound.class)
    String deletedInOutlook(Model model) {
        return message(model, "This email was deleted or moved in Outlook.");
    }

    @ExceptionHandler(RestClientException.class)
    String mailboxUnavailable(RestClientException e, Model model) {
        log.warn("Could not read from the mailbox", e);
        return message(model, "Outlook did not return this email. Try again later.");
    }

    @ExceptionHandler(AiException.class)
    String modelUnavailable(AiException e, Model model) {
        log.warn("The model gave no answer", e);
        return message(model, "The AI did not answer. Try again later.");
    }

    @ExceptionHandler(NotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    String notFound(Model model) {
        return message(model, "This is no longer available.");
    }

    private static String message(Model model, String text) {
        model.addAttribute("text", text);
        return "message";
    }
}
