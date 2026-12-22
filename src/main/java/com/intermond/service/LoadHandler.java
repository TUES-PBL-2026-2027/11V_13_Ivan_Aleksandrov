package com.intermond.service;

import com.intermond.domain.Company;
import com.intermond.domain.Email;
import com.intermond.domain.LoadData;
import com.intermond.domain.MailContext;
import com.intermond.domain.MailKind;
import com.intermond.domain.MailText;
import com.intermond.domain.Route;
import com.intermond.port.AiAnalyzer;
import com.intermond.repository.RouteRepository;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
class LoadHandler implements MailKindHandler {

    private final AiAnalyzer analyzer;
    private final RouteRepository routes;

    LoadHandler(AiAnalyzer analyzer, RouteRepository routes) {
        this.analyzer = analyzer;
        this.routes = routes;
    }

    @Override
    public MailKind kind() {
        return MailKind.LOAD;
    }

    @Override
    public Map<String, Object> extract(MailText mail, MailContext context) {
        LoadData data = analyzer.extractLoad(mail, context);
        return new Fields().with("company", data.company()).with("origin", data.origin())
                .with("destination", data.destination()).with("loadKg", data.loadKg()).toMap();
    }

    @Override
    public void store(Email email, Company company, ConfirmationForm form) {
        routes.save(new Route(company, email, form.origin(), form.destination(), form.loadKg()));
    }
}
