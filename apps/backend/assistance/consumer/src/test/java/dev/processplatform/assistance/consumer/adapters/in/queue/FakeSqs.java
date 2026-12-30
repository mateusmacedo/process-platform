package dev.processplatform.assistance.consumer.adapters.in.queue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Um SQS de mentira no protocolo JSON do SDK, que guarda cada chamada, como
 * {@code operação corpo}, e a entrega em {@code /calls}.
 */
final class FakeSqs {

  private final List<String> calls = new CopyOnWriteArrayList<>();

  private FakeSqs() {
  }

  static String serve() {
    FakeSqs queue = new FakeSqs();
    try {
      HttpServer server = HttpServer.create(
          new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
      server.createContext("/calls", queue::tell);
      server.createContext("/", queue::accept);
      server.start();
      return "http://localhost:" + server.getAddress().getPort();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  private void accept(HttpExchange exchange) throws IOException {
    String operation = exchange.getRequestHeaders().getFirst("X-Amz-Target");
    calls.add(operation + " " + new String(
        exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
    reply(exchange, "{}");
  }

  private void tell(HttpExchange exchange) throws IOException {
    reply(exchange, new ObjectMapper().writeValueAsString(calls));
    calls.clear();
  }

  private static void reply(HttpExchange exchange, String body)
      throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type",
        "application/x-amz-json-1.0");
    exchange.sendResponseHeaders(200, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }
}
