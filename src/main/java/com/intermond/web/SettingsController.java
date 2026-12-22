package com.intermond.web;

import com.intermond.service.CompanyService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class SettingsController {

    private final CompanyService companies;

    public SettingsController(CompanyService companies) {
        this.companies = companies;
    }

    @PostMapping("/settings/company")
    public String company(@RequestParam String name) {
        companies.setOurCompany(name);
        return "redirect:/";
    }
}
