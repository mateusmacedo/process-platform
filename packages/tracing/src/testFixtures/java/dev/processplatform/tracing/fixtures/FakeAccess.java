package dev.processplatform.tracing.fixtures;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.awaitility.Awaitility;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Um {@code access} de mentira, por HTTP, que guarda o contexto de trace de cada
 * chamada. No mesmo endereço, um Collector que conta os envios e não responde.
 *
 * <p>
 * WHY: o perfil e a classe de teste são carregados por class loaders diferentes;
 * o teste lê as chamadas pela rota {@code /received}.
 */
public final class FakeAccess {

  private final List<String> received = new CopyOnWriteArrayList<>();
  private final AtomicInteger exports = new AtomicInteger();
  private final String me;

  private FakeAccess(String me) {
    this.me = me;
  }

  /**
   * Sobe o servidor, que responde a pessoa {@code p-ana} no workspace
   * {@code w-1} com as permissões dadas, e devolve o endereço dele.
   */
  public static String serve(String... permissions) {
    String granted = Stream.of(permissions)
        .map(permission -> "\"" + permission + "\"")
        .collect(Collectors.joining(","));
    FakeAccess access = new FakeAccess(
        "{\"id\":\"p-ana\",\"workspaces\":[{\"id\":\"w-1\",\"permissions\":["
            + granted + "]}]}");
    try {
      HttpServer server = HttpServer.create(
          new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
      server.createContext("/me", access::answerTheCaller);
      server.createContext("/received", access::tellAndForget);
      server.createContext("/v1/traces", access::holdTheExport);
      server.createContext("/exports", access::tellTheExports);
      server.start();
      return "http://localhost:" + server.getAddress().getPort();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  /**
   * O {@code traceparent|tracestate|baggage} da chamada do trace, ou vazio
   * quando não houve chamada dele.
   */
  public static String received(String url, String traceId) {
    return Stream.of(read(url + "/received").split(","))
        .filter(call -> call.contains(traceId)).findFirst().orElse("");
  }

  /** Espera até 5 s o primeiro envio ao Collector, que fica sem resposta. */
  public static void awaitAnExport(String url) {
    Awaitility.await("o envio ao Collector").atMost(Duration.ofSeconds(5))
        .until(() -> read(url + "/exports"), exports -> !"0".equals(exports));
  }

  private static String read(String url) {
    try (HttpClient client = HttpClient.newHttpClient()) {
      return client.send(HttpRequest.newBuilder(URI.create(url)).build(),
          HttpResponse.BodyHandlers.ofString()).body();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new AssertionError(interrupted);
    }
  }

  private void answerTheCaller(HttpExchange exchange) throws IOException {
    received.add(exchange.getRequestHeaders().getFirst("traceparent") + "|"
        + exchange.getRequestHeaders().getFirst("tracestate") + "|"
        + exchange.getRequestHeaders().getFirst("baggage"));
    reply(exchange, "application/json", me);
  }

  private void tellAndForget(HttpExchange exchange) throws IOException {
    String calls = String.join(",", received);
    received.clear();
    reply(exchange, "text/plain", calls);
  }

  private void holdTheExport(HttpExchange exchange) {
    exports.incrementAndGet();
  }

  private void tellTheExports(HttpExchange exchange) throws IOException {
    reply(exchange, "text/plain", exports.toString());
  }

  private static void reply(HttpExchange exchange, String type, String body)
      throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", type);
    exchange.sendResponseHeaders(200, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }
}
