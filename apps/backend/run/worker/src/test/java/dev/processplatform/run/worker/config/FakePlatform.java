package dev.processplatform.run.worker.config;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;

/**
 * O que o worker chama por HTTP, num servidor só: o segredo, o token, o process
 * e o Collector. Guarda o traceparent e o id do pedido recebidos em cada caminho.
 */
public class FakePlatform implements QuarkusTestResourceLifecycleManager {

  /** Com esta chave no mapa, o Collector aceita o envio e nunca responde. */
  static final String HOLD_TRACES = "hold-traces";
  /** O prefixo da chave dos ids de pedido recebidos num caminho. */
  static final String REQUEST_ID_OF = "request-id ";

  private final Map<String, List<String>> received = new ConcurrentHashMap<>();
  private HttpServer server;

  @Override
  public Map<String, String> start() {
    try {
      server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
    } catch (IOException unavailable) {
      throw new UncheckedIOException(unavailable);
    }
    server.createContext("/", this::answer);
    server.start();
    String url = "http://localhost:" + server.getAddress().getPort();
    return Map.of("quarkus.otel.exporter.otlp.endpoint", url,
        "quarkus.rest-client.process.url", url + "/process",
        "quarkus.oidc-client.auth-server-url", url + "/oauth",
        "quarkus.secretsmanager.endpoint-override", url,
        "quarkus.secretsmanager.aws.region", "us-east-1",
        "quarkus.secretsmanager.aws.credentials.type", "static",
        "quarkus.secretsmanager.aws.credentials.static-provider.access-key-id",
        "test",
        "quarkus.secretsmanager.aws.credentials.static-provider"
            + ".secret-access-key",
        "test");
  }

  private void answer(HttpExchange exchange) throws IOException {
    String path = exchange.getRequestURI().getPath();
    String parent = exchange.getRequestHeaders().getFirst("traceparent");
    received.computeIfAbsent(path, key -> new CopyOnWriteArrayList<>())
        .add(String.valueOf(parent));
    String requestId = exchange.getRequestHeaders().getFirst("X-Request-Id");
    received.computeIfAbsent(REQUEST_ID_OF + path,
        key -> new CopyOnWriteArrayList<>()).add(String.valueOf(requestId));
    if (path.equals("/v1/traces") && received.containsKey(HOLD_TRACES)) {
      return;
    }
    String target = exchange.getRequestHeaders().getFirst("X-Amz-Target");
    int status = 200;
    String body = "{}";
    if (target != null) {
      body = "{\"SecretString\":\"{\\\"client_secret\\\":\\\"s\\\"}\"}";
    } else if (path.startsWith("/oauth")) {
      body = "{\"access_token\":\"t\",\"token_type\":\"Bearer\","
          + "\"expires_in\":3600}";
    } else if (path.startsWith("/process")) {
      status = 404;
    }
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", target == null
        ? "application/json"
        : "application/x-amz-json-1.1");
    exchange.sendResponseHeaders(status, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }

  @Override
  public void inject(TestInjector injector) {
    injector.injectIntoFields(received,
        new TestInjector.MatchesType(Map.class));
  }

  @Override
  public void stop() {
    server.stop(0);
  }
}
