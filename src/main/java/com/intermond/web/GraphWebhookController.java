package com.intermond.web;

import com.intermond.service.ChangeNotificationService;
import com.intermond.service.ChangeNotificationService.Change;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Called by Microsoft Graph, not by our pages. It must be answered within 3 seconds. */
@RestController
@RequestMapping(GraphWebhookController.PATH)
public class GraphWebhookController {

    public static final String PATH = "/graph/notifications";

    record Notification(List<Change> value) {
    }

    private final ChangeNotificationService notifications;

    public GraphWebhookController(ChangeNotificationService notifications) {
        this.notifications = notifications;
    }

    /** Microsoft's check that this address is ours: it wants its token back as plain text. */
    @PostMapping(params = "validationToken", produces = MediaType.TEXT_PLAIN_VALUE)
    String validate(@RequestParam String validationToken) {
        return validationToken;
    }

    @PostMapping(params = "!validationToken")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void receive(@RequestBody Notification notification) {
        if (notification.value() != null) {
            notifications.changed(notification.value());
        }
    }
}
