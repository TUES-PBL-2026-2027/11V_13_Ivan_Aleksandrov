package com.intermond.demo;

import com.intermond.IntermondApplication;
import com.intermond.TestcontainersConfiguration;
import org.springframework.boot.SpringApplication;

/**
 * The real app with an invented mailbox, drive and AI, already signed in: http://127.0.0.1:8081.
 * It is test code, so it is never part of the built app. Changed templates and styles show on reload.
 */
public class DemoApplication {

    public static void main(String[] args) {
        SpringApplication.from(IntermondApplication::main)
                .with(TestcontainersConfiguration.class, DemoConfiguration.class)
                .run("--server.port=8081", "--server.address=127.0.0.1",
                        "--CLIENT_ID=demo", "--CLIENT_SECRET=demo", "--TENANT_ID=demo", "--ANTHROPIC_API_KEY=demo",
                        "--intermond.entra-logout-uri=http://127.0.0.1:8081/login",
                        "--spring.thymeleaf.cache=false",
                        "--spring.thymeleaf.prefix=file:src/main/resources/templates/",
                        "--spring.web.resources.static-locations=file:src/main/resources/static/");
    }
}
