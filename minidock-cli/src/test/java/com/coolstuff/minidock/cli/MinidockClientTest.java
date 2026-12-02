package com.coolstuff.minidock.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MinidockClientTest {

    private HttpServer server;
    private MinidockClient client;
    private final AtomicReference<String> lastRequest = new AtomicReference<>();
    private final AtomicReference<String> lastBody = new AtomicReference<>();

    private void stub(String path, int status, String contentType, String body) {
        server.createContext(path, ex -> {
            lastRequest.set(ex.getRequestMethod() + " " + ex.getRequestURI().getPath());
            lastBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", contentType);
            ex.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                ex.getResponseBody().write(bytes);
            }
            ex.close();
        });
    }

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.start();
        client = new MinidockClient(URI.create("http://127.0.0.1:" + server.getAddress().getPort()));
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void listParsesContainerArrayFromApi() throws Exception {
        stub("/containers", 200, "application/json", "[{\"id\":\"c1\",\"status\":\"RUNNING\",\"extra\":1}]");
        List<ContainerResponse> containers = client.list();
        assertEquals("c1", containers.get(0).id());
        assertEquals("RUNNING", containers.get(0).status());
    }

    @Test
    void createPostsJsonAndParsesResponse() throws Exception {
        stub("/containers", 201, "application/json", "{\"id\":\"c1\",\"status\":\"CREATED\"}");
        ContainerResponse r = client.create("c1", List.of("/bin/sh", "-c", "echo hi"), "/rootfs", null, 1024L);
        assertEquals("POST /containers", lastRequest.get());
        assertEquals("CREATED", r.status());
        org.junit.jupiter.api.Assertions.assertTrue(lastBody.get().contains("\"memoryLimitBytes\":1024"));
        org.junit.jupiter.api.Assertions.assertTrue(lastBody.get().contains("\"/bin/sh\""));
    }

    @Test
    void stopPostsToStopEndpoint() throws Exception {
        stub("/containers/c1/stop", 200, "application/json", "{\"id\":\"c1\",\"status\":\"STOPPED\"}");
        assertEquals("STOPPED", client.stop("c1").status());
        assertEquals("POST /containers/c1/stop", lastRequest.get());
    }

    @Test
    void removeSendsDelete() throws Exception {
        stub("/containers/c1", 204, "text/plain", "");
        client.remove("c1");
        assertEquals("DELETE /containers/c1", lastRequest.get());
    }

    @Test
    void removeConflictThrowsWithServerMessage() {
        stub("/containers/c1", 409, "application/json", "{\"error\":\"container is running\"}");
        MinidockClient.ApiException e = assertThrows(MinidockClient.ApiException.class, () -> client.remove("c1"));
        assertEquals(409, e.status());
    }

    @Test
    void logsReturnsBodyText() throws Exception {
        stub("/containers/c1/logs", 200, "text/plain", "line1\n");
        assertEquals("line1\n", client.logs("c1"));
    }

    @Test
    void notFoundThrowsApiException() {
        stub("/containers/ghost/logs", 404, "application/json", "{\"error\":\"nope\"}");
        assertEquals(404, assertThrows(MinidockClient.ApiException.class, () -> client.logs("ghost")).status());
    }
}
