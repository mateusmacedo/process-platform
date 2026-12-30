package dev.processplatform.assistance.adapters.in.rest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** Um {@code access} de mentira que responde sempre 503. */
final class FailingAccessServer {

  private FailingAccessServer() {
  }

  static String serve() {
    try {
      HttpServer server = HttpServer.create(
          new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
      server.createContext("/", FailingAccessServer::answer);
      server.start();
      return "http://localhost:" + server.getAddress().getPort();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  private static void answer(HttpExchange exchange) throws IOException {
    byte[] bytes = ("{\"error\":{\"code\":\"made_by_the_access\","
        + "\"message\":\"segredo-do-access\"}}")
        .getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json");
    exchange.sendResponseHeaders(503, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }
}
