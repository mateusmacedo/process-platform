package dev.processplatform.inference.langchain4j;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/** Um fornecedor de mentira em {@code localhost}, que grava o que recebeu. */
final class FakeProvider implements AutoCloseable {

  record Received(String method, String path, TreeMap<String, String> headers,
      String body) {
  }

  /** O corpo de uma resposta, escrito em pedaços. */
  interface Script {
    void write(HttpExchange exchange) throws IOException;
  }

  private final HttpServer server;
  private final ExecutorService executor = Executors.newCachedThreadPool();
  private final List<Received> received = new CopyOnWriteArrayList<>();

  FakeProvider(Function<Received, Script> responder) {
    try {
      server = HttpServer.create(
          new InetSocketAddress(InetAddress.getByName("localhost"), 0), 0);
    } catch (IOException cause) {
      throw new UncheckedIOException(cause);
    }
    server.setExecutor(executor);
    server.createContext("/", exchange -> {
      Received request = received(exchange);
      try (exchange) {
        responder.apply(request).write(exchange);
      } catch (IOException clientGone) {
        ignore(clientGone);
      }
    });
    server.start();
  }

  // WHY: o cliente que cancela ou estoura o prazo derruba a escrita, e o teste
  // que o exige olha o pedido gravado, e não esta falha.
  private static void ignore(IOException clientGone) {
    Objects.requireNonNull(clientGone);
  }

  private Received received(HttpExchange exchange) throws IOException {
    TreeMap<String, String> headers = new TreeMap<>(
        String.CASE_INSENSITIVE_ORDER);
    exchange.getRequestHeaders()
        .forEach((name, values) -> headers.put(name,
            String.join(",", values)));
    Received request = new Received(exchange.getRequestMethod(),
        exchange.getRequestURI().getPath(), headers, new String(
            exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
    received.add(request);
    return request;
  }

  static Script events(String... events) {
    return exchange -> {
      OutputStream body = open(exchange);
      send(body, events);
    };
  }

  /** Entrega o começo, espera o sinal, com prazo, e entrega o resto. */
  static Script paused(String[] first, CountDownLatch resume, long millis,
      String[] rest) {
    return exchange -> {
      OutputStream body = open(exchange);
      send(body, first);
      await(resume, millis);
      send(body, rest);
    };
  }

  static Script status(int status, String json) {
    return exchange -> {
      byte[] body = json.getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().add("Content-Type", "application/json");
      exchange.sendResponseHeaders(status, body.length);
      exchange.getResponseBody().write(body);
    };
  }

  static Script redirect(int status, URI target) {
    return exchange -> {
      exchange.getResponseHeaders().add("Location", target.toString());
      exchange.sendResponseHeaders(status, -1);
    };
  }

  private static OutputStream open(HttpExchange exchange) throws IOException {
    exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
    exchange.sendResponseHeaders(200, 0);
    return exchange.getResponseBody();
  }

  private static void send(OutputStream body, String[] events)
      throws IOException {
    for (String event : events) {
      body.write(event.getBytes(StandardCharsets.UTF_8));
      body.flush();
    }
  }

  private static void await(CountDownLatch latch, long millis) {
    try {
      latch.await(millis, TimeUnit.MILLISECONDS);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }

  URI endpoint() {
    return URI
        .create("http://localhost:" + server.getAddress().getPort() + "/v1");
  }

  List<Received> received() {
    return received;
  }

  @Override
  public void close() {
    server.stop(0);
    executor.shutdownNow();
  }
}
