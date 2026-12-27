package com.campus.event.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

/**
 * A browser-like HTTP session for integration tests: it owns its cookie jar,
 * fetches a CSRF cookie/token, logs in through the public API and sends the
 * CSRF header on every state-changing request.
 */
public class ApiSession {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final String baseUrl;
    private final HttpClient client;
    private String csrfToken = "";

    public ApiSession(int port) {
        this.baseUrl = "http://127.0.0.1:" + port;
        CookieManager cookies = new CookieManager();
        cookies.setCookiePolicy(CookiePolicy.ACCEPT_ALL);
        this.client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .cookieHandler(cookies)
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    public ApiResponse fetchCsrf() {
        ApiResponse response = get("/api/auth/csrf");
        if (response.status() != 200) {
            throw new IllegalStateException("Could not obtain CSRF token: " + response);
        }
        csrfToken = response.body().path("token").asText();
        return response;
    }

    public ApiResponse login(String username, String password) {
        fetchCsrf();
        ApiResponse response = send("POST", "/api/auth/login",
                Map.of("username", username, "password", password), true);
        if (response.status() == 200) {
            fetchCsrf();
        }
        return response;
    }

    public ApiSession loggedIn(String username, String password) {
        ApiResponse response = login(username, password);
        if (response.status() != 200) {
            throw new IllegalStateException("Login failed for " + username + ": " + response);
        }
        return this;
    }

    public ApiResponse get(String path) {
        return send("GET", path, null, false);
    }

    public ApiResponse post(String path) {
        return send("POST", path, null, true);
    }

    public ApiResponse post(String path, Object body) {
        return send("POST", path, body, true);
    }

    public ApiResponse put(String path, Object body) {
        return send("PUT", path, body, true);
    }

    public ApiResponse delete(String path) {
        return send("DELETE", path, null, true);
    }

    private ApiResponse send(String method, String path, Object body, boolean csrfProtected) {
        try {
            if (csrfProtected && csrfToken.isEmpty()) {
                fetchCsrf();
            }
            HttpRequest.BodyPublisher publisher = body == null
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body));
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .timeout(Duration.ofSeconds(20))
                    .header("Accept", "application/json");
            if (body != null) {
                builder.header("Content-Type", "application/json");
            }
            if (csrfProtected) {
                builder.header("X-XSRF-TOKEN", csrfToken);
            }
            HttpRequest request = builder.method(method, publisher).build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            String text = response.body();
            JsonNode node = text == null || text.isBlank() ? JSON.nullNode() : JSON.readTree(text);
            return new ApiResponse(response.statusCode(), node);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("HTTP request interrupted", ex);
        } catch (Exception ex) {
            throw new IllegalStateException("HTTP " + method + " " + path + " failed", ex);
        }
    }
}
