package com.intermond.web;

import com.intermond.domain.FleetChange;
import com.intermond.domain.Load;
import com.intermond.domain.LoadDetails;
import com.intermond.domain.LoadStatus;
import com.intermond.domain.OfferKind;
import com.intermond.domain.Truck;
import com.intermond.domain.TruckDetails;
import com.intermond.domain.TruckStatus;
import com.intermond.service.AssistantService;
import com.intermond.service.FleetService;
import com.intermond.service.RefusedException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class FleetController {

    private static final String CHECK = "Some required fields are empty, or a number is wrong. Check the form.";
    private static final String FILLED = "Check the filled-in form, then save it.";
    private static final LoadDetails EMPTY_LOAD =
            new LoadDetails(null, null, null, null, null, null, LoadStatus.OPEN, null);
    private static final TruckDetails EMPTY_TRUCK = new TruckDetails(null, null, null, null, null, TruckStatus.FREE, null);

    private final FleetService fleet;
    private final AssistantService assistant;

    public FleetController(FleetService fleet, AssistantService assistant) {
        this.fleet = fleet;
        this.assistant = assistant;
    }

    @GetMapping("/fleet")
    public String list(Model model) {
        model.addAttribute("loads", fleet.loads());
        model.addAttribute("trucks", fleet.trucks());
        return "fleet";
    }

    @GetMapping("/fleet/load")
    public String loadForm(@RequestParam(required = false) Integer id, Model model) {
        if (id == null) {
            return loadPage(model, null, null, EMPTY_LOAD, null);
        }
        Load load = fleet.load(id);
        return loadPage(model, id, load.getVersion(), load.getDetails(), null);
    }

    @GetMapping("/fleet/truck")
    public String truckForm(@RequestParam(required = false) Integer id, Model model) {
        if (id == null) {
            return truckPage(model, null, null, EMPTY_TRUCK, null);
        }
        Truck truck = fleet.truck(id);
        return truckPage(model, id, truck.getVersion(), truck.getDetails(), null);
    }

    @PostMapping("/fleet/load")
    public String saveLoad(@AuthenticationPrincipal OidcUser user, @RequestParam(required = false) Integer id,
            @RequestParam(required = false) Integer version, @ModelAttribute("form") @Valid LoadDetails form,
            BindingResult result, Model model) {
        if (result.hasErrors()) {
            return loadPage(model, id, version, form, CHECK);
        }
        try {
            fleet.saveLoad(id, version, form, SignInSuccessHandler.displayName(user));
        } catch (RefusedException e) {
            return loadPage(model, id, version, form, e.getMessage());
        }
        return "redirect:/fleet";
    }

    @PostMapping("/fleet/truck")
    public String saveTruck(@AuthenticationPrincipal OidcUser user, @RequestParam(required = false) Integer id,
            @RequestParam(required = false) Integer version, @ModelAttribute("form") @Valid TruckDetails form,
            BindingResult result, Model model) {
        if (result.hasErrors()) {
            return truckPage(model, id, version, form, CHECK);
        }
        try {
            fleet.saveTruck(id, version, form, SignInSuccessHandler.displayName(user));
        } catch (RefusedException e) {
            return truckPage(model, id, version, form, e.getMessage());
        }
        return "redirect:/fleet";
    }

    @PostMapping("/fleet/ai")
    public String readChange(@AuthenticationPrincipal OidcUser user,
            @RequestParam @NotBlank @Size(max = 10_000) String text, Model model) {
        FleetChange change = assistant.readFleetChange(user.getName(), text);
        if (change.kind() == OfferKind.LOAD) {
            Integer version = change.id() == null ? null : fleet.load(change.id()).getVersion();
            return loadPage(model, change.id(), version, change.load(), FILLED);
        }
        Integer version = change.id() == null ? null : fleet.truck(change.id()).getVersion();
        return truckPage(model, change.id(), version, change.truck(), FILLED);
    }

    @PostMapping("/fleet/load/{id}/target")
    public String loadTarget(@AuthenticationPrincipal OidcUser user, @PathVariable int id,
            @RequestParam @Positive @Digits(integer = 10, fraction = 2) BigDecimal price) {
        fleet.setTarget(user.getName(), id, price);
        return "redirect:/fleet/load?id=" + id;
    }

    private String loadPage(Model model, Integer id, Integer version, LoadDetails form, String notice) {
        model.addAttribute("id", id);
        model.addAttribute("version", version);
        model.addAttribute("form", form);
        model.addAttribute("target", id == null ? null : fleet.load(id).getTargetPrice());
        if (notice != null) {
            model.addAttribute("notice", notice);
        }
        return "load_form";
    }

    private String truckPage(Model model, Integer id, Integer version, TruckDetails form, String notice) {
        model.addAttribute("id", id);
        model.addAttribute("version", version);
        model.addAttribute("form", form);
        if (notice != null) {
            model.addAttribute("notice", notice);
        }
        return "truck_form";
    }
}
