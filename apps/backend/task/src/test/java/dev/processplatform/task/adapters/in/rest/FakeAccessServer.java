package dev.processplatform.task.adapters.in.rest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Um {@code access} de mentira, por HTTP, para o cliente REST de verdade: a
 * Ana participa do workspace w-1 e o servidor guarda o {@code X-Request-Id} de
 * cada chamada. Serve também um JWKS sem chaves, para um token qualquer ser
 * recusado com 401.
 *
 * <p>
 * WHY: o perfil e a classe de teste são carregados por class loaders
 * diferentes; o teste lê os ids pela rota {@code /received}, e não por um campo
 * estático.
 */
final class FakeAccessServer {

  private final List<String> received = new CopyOnWriteArrayList<>();

  private FakeAccessServer() {
  }

  /** Sobe o servidor numa porta livre e devolve o endereço dele. */
  static String serve() {
    FakeAccessServer access = new FakeAccessServer();
    try {
      HttpServer server = HttpServer.create(
          new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
      server.createContext("/me", exchange -> access.answer(exchange,
          "{\"id\":\"p-ana\",\"workspaces\":[{\"id\":\"w-1\","
              + "\"permissions\":[\"tasks:read\"]}]}"));
      server.createContext("/workspaces/w-1/members/p-ana",
          exchange -> access.answer(exchange,
              "{\"personId\":\"p-ana\",\"roles\":[],\"groups\":[],"
                  + "\"attributes\":{}}"));
      server.createContext("/received", access::tellAndForget);
      server.createContext("/.well-known/jwks.json", exchange -> reply(
          exchange, "application/json", "{\"keys\":[]}"));
      server.start();
      return "http://localhost:" + server.getAddress().getPort();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  private void answer(HttpExchange exchange, String body) throws IOException {
    received.add(String.valueOf(
        exchange.getRequestHeaders().getFirst("X-Request-Id")));
    reply(exchange, "application/json", body);
  }

  private void tellAndForget(HttpExchange exchange) throws IOException {
    String ids = String.join(",", received);
    received.clear();
    reply(exchange, "text/plain", ids);
  }

  static void reply(HttpExchange exchange, String type, String body)
      throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", type);
    exchange.sendResponseHeaders(200, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }
}
