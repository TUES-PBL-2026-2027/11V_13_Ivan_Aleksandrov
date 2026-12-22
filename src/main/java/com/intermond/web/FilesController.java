package com.intermond.web;

import com.intermond.service.FileSyncService;
import com.intermond.service.SyncCoordinator;
import com.intermond.service.SyncCoordinator.Type;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

@Controller
public class FilesController {

    private final FileSyncService files;
    private final SyncCoordinator syncs;

    public FilesController(FileSyncService files, SyncCoordinator syncs) {
        this.files = files;
        this.syncs = syncs;
    }

    @GetMapping("/files")
    public String list(@AuthenticationPrincipal OidcUser user, Model model) {
        model.addAttribute("syncing", syncs.isRunning(Type.FILES, user.getName()));
        model.addAttribute("syncFailed", syncs.hasFailed(Type.FILES, user.getName()));
        model.addAttribute("files", files.files(user.getName()));
        return "files";
    }

    @PostMapping("/files/sync")
    public String sync(@AuthenticationPrincipal OidcUser user) {
        syncs.requestFileSync(user.getName());
        return "redirect:/files";
    }
}
