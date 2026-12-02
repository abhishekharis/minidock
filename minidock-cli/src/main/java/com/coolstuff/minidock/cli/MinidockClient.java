package com.coolstuff.minidock.cli;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Thin HTTP client over the minidock REST API. */
public class MinidockClient {

    /** Non-2xx response from the API. */
    public static class ApiException extends IOException {
        private final int status;

        public ApiException(int status, String message) {
            super("HTTP " + status + ": " + message);
            this.status = status;
        }

        public int status() {
            return status;
        }
    }

    private final URI baseUrl;
    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper json = JsonMapper.builder()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .build();

    public MinidockClient(URI baseUrl) {
        this.baseUrl = baseUrl;
    }

    public ContainerResponse create(String id, List<String> command, String rootfs,
            Long cpuMaxMicros, Long memoryLimitBytes) throws IOException, InterruptedException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", id);
        body.put("command", command);
        body.put("rootfs", rootfs);
        if (cpuMaxMicros != null) {
            body.put("cpuMaxMicros", cpuMaxMicros);
        }
        if (memoryLimitBytes != null) {
            body.put("memoryLimitBytes", memoryLimitBytes);
        }
        HttpRequest req = request("/containers")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                .build();
        return json.readValue(send(req), ContainerResponse.class);
    }

    public ContainerResponse start(String id) throws IOException, InterruptedException {
        return post("/containers/" + enc(id) + "/start");
    }

    public List<ContainerResponse> list() throws IOException, InterruptedException {
        String body = send(request("/containers").GET().build());
        return json.readValue(body, new TypeReference<List<ContainerResponse>>() { });
    }

    public ContainerResponse stop(String id) throws IOException, InterruptedException {
        return post("/containers/" + enc(id) + "/stop");
    }

    public void remove(String id) throws IOException, InterruptedException {
        send(request("/containers/" + enc(id)).DELETE().build());
    }

    public String logs(String id) throws IOException, InterruptedException {
        return send(request("/containers/" + enc(id) + "/logs").GET().build());
    }

    private ContainerResponse post(String path) throws IOException, InterruptedException {
        HttpRequest req = request(path).POST(HttpRequest.BodyPublishers.noBody()).build();
        return json.readValue(send(req), ContainerResponse.class);
    }

    private HttpRequest.Builder request(String path) {
        String base = baseUrl.toString();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return HttpRequest.newBuilder(URI.create(base + path));
    }

    private String send(HttpRequest req) throws IOException, InterruptedException {
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() / 100 != 2) {
            throw new ApiException(res.statusCode(), res.body());
        }
        return res.body();
    }

    private static String enc(String id) {
        return URLEncoder.encode(id, StandardCharsets.UTF_8);
    }
}
