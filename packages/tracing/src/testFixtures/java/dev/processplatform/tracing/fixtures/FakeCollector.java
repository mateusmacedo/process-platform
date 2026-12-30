package dev.processplatform.tracing.fixtures;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.TraceFlags;
import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.context.Context;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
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
import java.util.zip.GZIPInputStream;
import org.awaitility.Awaitility;

/**
 * Um Collector de mentira que guarda o que chega pela rede, para o teste de uma
 * aplicação provar que o span sai dela limpo.
 *
 * <p>
 * WHY: o perfil e a classe de teste são carregados por class loaders diferentes;
 * o teste lê os envios pela rota {@code /received}.
 */
public final class FakeCollector {

  private static final String ROUTE = "/v1/pessoas/{id}";
  private static final String CARD = "11111111-2222-3333-4444-555555555555";
  private static final String PERSON = "ana@example.com";
  private static final String SECRET = "segredo";
  private static final String FAILURE = "falha do cartão";

  // WHY: o nome e os valores somam tudo o que a limpeza precisa tirar.
  private static final List<String> FORBIDDEN = List.of(PERSON, SECRET, CARD,
      FAILURE, "url.query", "url.path", "exception.message",
      "exception.stacktrace");

  private final ByteArrayOutputStream received = new ByteArrayOutputStream();

  private FakeCollector() {
  }

  /** Sobe o servidor e devolve o endereço dele. */
  public static String serve() {
    FakeCollector collector = new FakeCollector();
    try {
      HttpServer server = HttpServer.create(
          new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
      server.createContext("/v1/traces", collector::keep);
      server.createContext("/received", collector::tell);
      server.start();
      return "http://localhost:" + server.getAddress().getPort();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  /**
   * Encerra, pelo SDK da aplicação, um span com endereço, query, identificador,
   * mensagem de exceção e tracestate, e reprova se algum deles chegar ao
   * Collector.
   */
  public static void assertReceivesOnlyCleanSpans(OpenTelemetry telemetry,
      String collectorUrl) {
    endADirtySpan(telemetry);

    String payload = Awaitility.await("o span limpo no Collector")
        .atMost(Duration.ofSeconds(10))
        .until(() -> read(collectorUrl),
            sent -> sent.contains(asSent("GET " + ROUTE)));

    if (!payload.contains(asSent(IllegalStateException.class.getName()))) {
      throw new AssertionError("o tipo da exceção não chegou");
    }
    for (String fragment : FORBIDDEN) {
      if (payload.contains(asSent(fragment))) {
        throw new AssertionError("chegou ao Collector: " + fragment);
      }
    }
  }

  private static void endADirtySpan(OpenTelemetry telemetry) {
    SpanContext caller = SpanContext.createFromRemoteParent(
        Traces.newTraceId(), Traces.PARENT_ID, TraceFlags.getSampled(),
        TraceState.builder().put("vendor", SECRET).build());
    String path = "/v1/pessoas/" + PERSON + "/cards/" + CARD;
    String message = FAILURE + " " + CARD + " de " + PERSON;
    Span span = telemetry.getTracer("cleaning-wiring")
        .spanBuilder("GET " + path + "?token=" + SECRET)
        .setParent(Context.root().with(Span.wrap(caller)))
        .setSpanKind(SpanKind.SERVER)
        .setAttribute("http.request.method", "GET")
        .setAttribute("http.route", ROUTE).setAttribute("url.path", path)
        .setAttribute("url.query", "token=" + SECRET).startSpan();
    span.recordException(new IllegalStateException(message));
    span.setStatus(StatusCode.ERROR, message);
    span.end();
  }

  // WHY: o protobuf leva o texto em UTF-8; a comparação é byte a byte.
  private static String asSent(String text) {
    return new String(text.getBytes(StandardCharsets.UTF_8),
        StandardCharsets.ISO_8859_1);
  }

  private static String read(String collectorUrl) {
    HttpRequest request = HttpRequest
        .newBuilder(URI.create(collectorUrl + "/received")).build();
    try (HttpClient client = HttpClient.newHttpClient()) {
      return client.send(request,
          HttpResponse.BodyHandlers.ofString(StandardCharsets.ISO_8859_1))
          .body();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new AssertionError(interrupted);
    }
  }

  private void keep(HttpExchange exchange) throws IOException {
    boolean compressed = "gzip"
        .equals(exchange.getRequestHeaders().getFirst("Content-Encoding"));
    try (InputStream body = compressed
        ? new GZIPInputStream(exchange.getRequestBody())
        : exchange.getRequestBody()) {
      byte[] sent = body.readAllBytes();
      synchronized (received) {
        received.writeBytes(sent);
      }
    }
    exchange.sendResponseHeaders(200, -1);
    exchange.close();
  }

  private void tell(HttpExchange exchange) throws IOException {
    byte[] bytes;
    synchronized (received) {
      bytes = received.toByteArray();
    }
    exchange.sendResponseHeaders(200, bytes.length == 0 ? -1 : bytes.length);
    if (bytes.length > 0) {
      exchange.getResponseBody().write(bytes);
    }
    exchange.close();
  }
}
