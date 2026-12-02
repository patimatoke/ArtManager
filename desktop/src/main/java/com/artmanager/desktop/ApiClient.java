package com.artmanager.desktop;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

public class ApiClient {
    public static final String API_URL = System.getProperty("artmanager.api", "https://artmanager-production.up.railway.app");
    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private volatile String accessToken;

    public Map<String,Object> post(String path, Object body) throws Exception {
        return sendJson("POST", path, body);
    }
    public Map<String,Object> patch(String path, Object body) throws Exception {
        return sendJson("PATCH", path, body);
    }
    public Map<String,Object> put(String path, Object body) throws Exception { return sendJson("PUT", path, body); }
    public void delete(String path) throws Exception { send("DELETE", path, null, null); }
    public Map<String,Object> getObject(String path) throws Exception {
        HttpResponse<String> response = send("GET", path, null, null);
        return mapper.readValue(response.body(), new TypeReference<>() {});
    }
    public String get(String path) throws Exception {
        return send("GET", path, null, null).body();
    }
    public Map<String,Object> sendJson(String method, String path, Object body) throws Exception {
        String json = mapper.writeValueAsString(body);
        HttpResponse<String> response = send(method, path, "application/json",
            HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
        return mapper.readValue(response.body(), new TypeReference<>() {});
    }
    private HttpResponse<String> send(String method, String path, String contentType,
                                      HttpRequest.BodyPublisher publisher) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(API_URL + path));
        if (contentType != null) b.header("Content-Type", contentType);
        // Public authentication endpoints must not receive an old/stale JWT.
        if (accessToken != null && !path.startsWith("/api/auth/"))
            b.header("Authorization", "Bearer " + accessToken);
        if (method.equals("GET")) b.GET();
        else b.method(method, publisher == null ? HttpRequest.BodyPublishers.noBody() : publisher);
        HttpResponse<String> response = client.send(b.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 400)
            throw new IllegalStateException("HTTP " + response.statusCode() + ": " + response.body());
        return response;
    }
    public void upload(String path, Path file) throws Exception {
        upload(path, file, Map.of());
    }
    public void upload(String path, Path file, Map<String,String> fields) throws Exception {
        String boundary = "ArtManager-" + UUID.randomUUID();
        String filename = file.getFileName().toString().replace("\"", "");
        String mime = Files.probeContentType(file);
        if (mime == null) mime = "application/octet-stream";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (Map.Entry<String,String> field : fields.entrySet()) {
            out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" +
                field.getKey() + "\"\r\n\r\n" + field.getValue() + "\r\n").getBytes(StandardCharsets.UTF_8));
        }
        out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" +
            filename + "\"\r\nContent-Type: " + mime + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(Files.readAllBytes(file));
        out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(API_URL + path))
            .header("Content-Type", "multipart/form-data; boundary=" + boundary)
            .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray()));
        if (accessToken != null) request.header("Authorization", "Bearer " + accessToken);
        HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 400)
            throw new IllegalStateException("HTTP " + response.statusCode() + ": " + response.body());
    }
    public byte[] getBytes(String path) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(API_URL + path)).GET();
        if (accessToken != null) request.header("Authorization", "Bearer " + accessToken);
        HttpResponse<byte[]> response = client.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() >= 400) {
            String message = new String(response.body(), StandardCharsets.UTF_8);
            throw new IllegalStateException("HTTP " + response.statusCode() + ": " + message);
        }
        return response.body();
    }
    public void setAccessToken(String token) { accessToken = token; }
    public boolean isSignedIn() { return accessToken != null && !accessToken.isBlank(); }
    public void clearAccessToken() { accessToken = null; }
}
