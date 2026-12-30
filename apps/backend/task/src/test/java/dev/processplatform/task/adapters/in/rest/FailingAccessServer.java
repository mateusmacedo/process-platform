package dev.processplatform.task.adapters.in.rest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Um {@code access} de mentira que falha do jeito que o teste escolher, pela
 * rota {@code /scenario/{nome}}, e conta as perguntas do {@code GET /me}, lidas
 * em {@code /asked}.
 *
 * <p>
 * WHY: como no {@link FakeAccessServer}, o teste fala com o servidor por HTTP,
 * porque o perfil e a classe de teste são carregados por class loaders
 * diferentes.
 */
final class FailingAccessServer {

  private static final long SLOWER_THAN_THE_CLIENT_MILLIS = 2_000;

  private final AtomicReference<String> scenario = new AtomicReference<>("401");
  private final List<String> asked = new CopyOnWriteArrayList<>();

  private FailingAccessServer() {
  }

  /** Sobe o servidor numa porta livre e devolve o endereço dele. */
  static String serve() {
    FailingAccessServer access = new FailingAccessServer();
    try {
      HttpServer server = HttpServer.create(
          new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
      server.createContext("/me", access::answer);
      server.createContext("/scenario/", access::choose);
      server.createContext("/asked", exchange -> reply(exchange, 200,
          String.valueOf(access.asked.size())));
      server.createContext("/.well-known/jwks.json",
          exchange -> reply(exchange, 200, "{\"keys\":[]}"));
      server.setExecutor(Executors.newCachedThreadPool(task -> {
        Thread thread = new Thread(task, "failing-access");
        thread.setDaemon(true);
        return thread;
      }));
      server.start();
      return "http://localhost:" + server.getAddress().getPort();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  private void choose(HttpExchange exchange) throws IOException {
    String path = exchange.getRequestURI().getPath();
    scenario.set(path.substring(path.lastIndexOf('/') + 1));
    asked.clear();
    reply(exchange, 200, "{}");
  }

  private void answer(HttpExchange exchange) throws IOException {
    String chosen = scenario.get();
    asked.add(chosen);
    switch (chosen) {
      case "dropped" -> exchange.close();
      case "unreadable" -> reply(exchange, 200, "<html>segredo-do-access");
      case "slow" -> {
        pause();
        reply(exchange, 200, "{}");
      }
      case "refused-unreadable" ->
        reply(exchange, 403, "<html>segredo-do-access");
      case "inactive" -> reply(exchange, 403, error("person_inactive"));
      case "404" -> reply(exchange, 404, error("identity_not_found"));
      default -> reply(exchange, Integer.parseInt(chosen),
          error("made_by_the_access"));
    }
  }

  private static String error(String code) {
    return "{\"error\":{\"code\":\"" + code + "\",\"message\":"
        + "\"segredo-do-access\",\"requestId\":\"req-access\"}}";
  }

  private static void pause() {
    try {
      Thread.sleep(SLOWER_THAN_THE_CLIENT_MILLIS);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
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
