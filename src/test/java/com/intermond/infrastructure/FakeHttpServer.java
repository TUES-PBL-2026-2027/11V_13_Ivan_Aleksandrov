package com.intermond.infrastructure;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;

/** Answers requests with prepared responses, in order, and records what was sent. */
public class FakeHttpServer implements AutoCloseable {

    public record Request(String method, String uri, String authorization, String prefer, String body) {
    }

    private record Response(int status, Map<String, String> headers, String body) {
    }

    public final List<Request> requests = new ArrayList<>();
    private final Queue<Response> responses = new ArrayDeque<>();
    private final HttpServer server;

    public FakeHttpServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            var headers = exchange.getRequestHeaders();
            requests.add(new Request(exchange.getRequestMethod(), exchange.getRequestURI().toString(),
                    headers.getFirst("Authorization"), headers.getFirst("Prefer"),
                    new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            Response response = responses.remove();
            response.headers().forEach(exchange.getResponseHeaders()::set);
            byte[] body = response.body().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(response.status(), body.length == 0 ? -1 : body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    public void willReturn(int status, String json) {
        responses.add(new Response(status, Map.of("Content-Type", "application/json"), json));
    }

    public void willRedirectTo(String location) {
        responses.add(new Response(302, Map.of("Location", location), ""));
    }

    public String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
