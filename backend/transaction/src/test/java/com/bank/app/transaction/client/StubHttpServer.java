package com.bank.app.transaction.client;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Minimal local HTTP server used to exercise the real {@code RestClient}
 * stack (headers, JSON bodies, status codes and timeouts) without any
 * external network access.
 */
final class StubHttpServer implements AutoCloseable {

  record RecordedRequest(String method, String path, String apiKey, String contentType, String body) {
  }

  private final HttpServer server;
  private final ExecutorService executor = Executors.newCachedThreadPool();
  private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
  private volatile int status = 200;
  private volatile String responseBody = "";
  private volatile String responseContentType = "application/json";
  private volatile long delayMillis = 0;

  StubHttpServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.setExecutor(executor);
    server.createContext("/", this::handle);
    server.start();
  }

  StubHttpServer respond(int status, String body) {
    this.status = status;
    this.responseBody = body;
    return this;
  }

  StubHttpServer delay(long millis) {
    this.delayMillis = millis;
    return this;
  }

  String baseUrl() {
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  List<RecordedRequest> requests() {
    return requests;
  }

  RecordedRequest lastRequest() {
    return requests.get(requests.size() - 1);
  }

  private void handle(HttpExchange exchange) throws IOException {
    try (exchange) {
      String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      requests.add(new RecordedRequest(
          exchange.getRequestMethod(),
          exchange.getRequestURI().getPath(),
          exchange.getRequestHeaders().getFirst("X-Service-Api-Key"),
          exchange.getRequestHeaders().getFirst("Content-Type"),
          body));

      if (delayMillis > 0) {
        try {
          Thread.sleep(delayMillis);
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
        }
      }

      byte[] payload = responseBody.getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().add("Content-Type", responseContentType);
      exchange.sendResponseHeaders(status, payload.length == 0 ? -1 : payload.length);
      if (payload.length > 0) {
        try (OutputStream out = exchange.getResponseBody()) {
          out.write(payload);
        }
      }
    } catch (IOException ignored) {
      // The client timed out or closed the connection; nothing left to do.
    }
  }

  @Override
  public void close() {
    server.stop(0);
    executor.shutdownNow();
  }
}
