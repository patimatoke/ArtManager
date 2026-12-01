package com.artmanager.desktop;

import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ApiClient {
    public static final String API_URL = System.getProperty("artmanager.api", "http://localhost:8080");
    private static final Pattern TOKEN_PATTERN = Pattern.compile("\\"token\\"\\s*:\\s*\\"([^\\"]+)\\"");
    private final HttpClient client = HttpClient.newHttpClient();
    private volatile String accessToken;

    public String post(String path, String json) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(API_URL + path))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
        if (accessToken != null && !accessToken.isBlank()) {
            builder.header("Authorization", "Bearer " + accessToken);
        }
        HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 400) {
            throw new IllegalStateException("HTTP " + response.statusCode() + ": " + response.body());
        }
        Matcher matcher = TOKEN_PATTERN.matcher(response.body());
        if (matcher.find()) {
            accessToken = matcher.group(1);
        }
        return response.body();
    }

    public String get(String path) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(API_URL + path)).GET();
        if (accessToken != null && !accessToken.isBlank()) {
            builder.header("Authorization", "Bearer " + accessToken);
        }
        HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 400) {
            throw new IllegalStateException("HTTP " + response.statusCode() + ": " + response.body());
        }
        return response.body();
    }

    public boolean isSignedIn() {
        return accessToken != null && !accessToken.isBlank();
    }

    public void clearAccessToken() {
        accessToken = null;
    }
}