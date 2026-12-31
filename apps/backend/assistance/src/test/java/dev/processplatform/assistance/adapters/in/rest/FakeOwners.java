package dev.processplatform.assistance.adapters.in.rest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Os serviços donos ({@code board}, {@code run}, {@code task} e
 * {@code process}) de mentira num servidor só, cada um sob o seu prefixo.
 *
 * <p>
 * WHY: o perfil e o teste são carregados por class loaders diferentes, então o
 * roteiro e os pedidos recebidos passam por HTTP. O servidor tem várias linhas
 * de execução para a resposta lenta não atrasar as consultas paralelas.
 */
final class FakeOwners {

  private static final ObjectMapper JSON = new ObjectMapper();

  private final Map<String, JsonNode> script = new ConcurrentHashMap<>();
  private final List<Map<String, String>> received = new CopyOnWriteArrayList<>();

  private FakeOwners() {
  }

  static String serve() {
    FakeOwners owners = new FakeOwners();
    try {
      HttpServer server = HttpServer.create(
          new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
      server.setExecutor(Executors.newCachedThreadPool(runnable -> {
        Thread thread = new Thread(runnable, "fake-owners");
        thread.setDaemon(true);
        return thread;
      }));
      server.createContext("/_script", owners::learn);
      server.createContext("/_requests", owners::tell);
      server.createContext("/_reset", owners::reset);
      server.createContext("/", owners::answer);
      server.start();
      return "http://localhost:" + server.getAddress().getPort();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  private void learn(HttpExchange exchange) throws IOException {
    JsonNode entry = JSON.readTree(exchange.getRequestBody().readAllBytes());
    script.put(key(entry.path("path").asText(), entry.path("cursor").asText()),
        entry);
    reply(exchange, 200, "{}");
  }

  private void tell(HttpExchange exchange) throws IOException {
    reply(exchange, 200, JSON.writeValueAsString(received));
  }

  private void reset(HttpExchange exchange) throws IOException {
    script.clear();
    received.clear();
    reply(exchange, 200, "{}");
  }

  private void answer(HttpExchange exchange) throws IOException {
    String path = exchange.getRequestURI().getPath();
    String query = exchange.getRequestURI().getQuery();
    received.add(Map.of("method", exchange.getRequestMethod(), "path", path,
        "query", orEmpty(query), "authorization",
        orEmpty(exchange.getRequestHeaders().getFirst("Authorization")),
        "requestId",
        orEmpty(exchange.getRequestHeaders().getFirst("X-Request-Id"))));
    JsonNode entry = script.get(key(path, cursorOf(query)));
    if (entry == null) {
      reply(exchange, 418, "{\"error\":\"unscripted\"}");
      return;
    }
    long delay = entry.path("delayMillis").asLong();
    CompletableFuture.delayedExecutor(delay, TimeUnit.MILLISECONDS)
        .execute(() -> replyLater(exchange, entry));
  }

  private static String key(String path, String cursor) {
    return path + "#" + cursor;
  }

  private static String cursorOf(String query) {
    for (String parameter : orEmpty(query).split("&")) {
      if (parameter.startsWith("cursor=")) {
        return parameter.substring("cursor=".length());
      }
    }
    return "";
  }

  private static String orEmpty(String value) {
    return value == null ? "" : value;
  }

  private static void replyLater(HttpExchange exchange, JsonNode entry) {
    try {
      reply(exchange, entry.path("status").asInt(),
          entry.path("body").asText());
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  private static void reply(HttpExchange exchange, int status, String body)
      throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }
}
