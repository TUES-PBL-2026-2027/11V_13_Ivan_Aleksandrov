package com.intermond.web;

import com.intermond.service.MailSyncService;
import com.intermond.service.SubscriptionService;
import com.intermond.service.SyncCoordinator;
import com.intermond.service.UserService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

/** Records the user after a successful Microsoft sign-in and starts reading and watching their data, then continues to the page they asked for. */
@Component
public class SignInSuccessHandler extends SavedRequestAwareAuthenticationSuccessHandler {

    private final UserService userService;
    private final SyncCoordinator syncs;
    private final SubscriptionService subscriptions;

    public SignInSuccessHandler(UserService userService, SyncCoordinator syncs,
            SubscriptionService subscriptions) {
        this.userService = userService;
        this.syncs = syncs;
        this.subscriptions = subscriptions;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
            Authentication authentication) throws ServletException, IOException {
        OidcUser user = (OidcUser) authentication.getPrincipal();
        userService.recordSignIn(user.getName(), displayName(user));
        syncs.requestMailSync(user.getName(), MailSyncService.PAGE_SIZE);
        syncs.requestFileSync(user.getName());
        subscriptions.watch(user.getName());
        super.onAuthenticationSuccess(request, response, authentication);
    }

    static String displayName(OidcUser user) {
        return user.getFullName() != null ? user.getFullName() : user.getPreferredUsername();
    }
}
