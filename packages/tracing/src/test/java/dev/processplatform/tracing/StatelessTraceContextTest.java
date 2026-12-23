package dev.processplatform.tracing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.propagation.TextMapGetter;
import io.opentelemetry.context.propagation.TextMapPropagator;
import io.opentelemetry.context.propagation.TextMapSetter;
import io.opentelemetry.sdk.autoconfigure.spi.ConfigProperties;
import io.quarkus.opentelemetry.runtime.propagation.TextMapPropagatorCustomizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import io.vertx.core.MultiMap;
import io.vertx.core.http.HttpMethod;
import io.vertx.core.net.SocketAddress;
import io.vertx.core.spi.observability.HttpRequest;

class StatelessTraceContextTest {

  private static final String TRACE_ID = "0af7651916cd43dd8448eb211c80319c";
  private static final String TRACEPARENT = "00-" + TRACE_ID
      + "-b7ad6b7169203331-01";

  private static final TextMapGetter<Map<String, String>> HEADERS = new TextMapGetter<>() {
    @Override
    public Iterable<String> keys(Map<String, String> carrier) {
      return carrier.keySet();
    }

    @Override
    public String get(Map<String, String> carrier, String key) {
      return carrier.get(key);
    }
  };

  private final TextMapPropagator propagator = customized(
      W3CTraceContextPropagator.getInstance());

  private static TextMapPropagator customized(TextMapPropagator received,
      String... untrustedPaths) {
    return new StatelessTraceContext(Optional.of(List.of(untrustedPaths)))
        .customize(context(received));
  }

  private static TextMapPropagatorCustomizer.Context context(
      TextMapPropagator received) {
    return new TextMapPropagatorCustomizer.Context() {
      @Override
      public TextMapPropagator propagator() {
        return received;
      }

      @Override
      public ConfigProperties otelConfigProperties() {
        return null;
      }
    };
  }

  private record Request(String uri) implements HttpRequest {
    @Override
    public int id() {
      return 0;
    }

    @Override
    public String absoluteURI() {
      return uri;
    }

    @Override
    public HttpMethod method() {
      return HttpMethod.POST;
    }

    @Override
    public MultiMap headers() {
      return MultiMap.caseInsensitiveMultiMap().add("traceparent", TRACEPARENT);
    }

    @Override
    public SocketAddress remoteAddress() {
      return null;
    }
  }

  private static final TextMapGetter<HttpRequest> REQUEST_HEADERS = new TextMapGetter<>() {
    @Override
    public Iterable<String> keys(HttpRequest carrier) {
      return carrier.headers().names();
    }

    @Override
    public String get(HttpRequest carrier, String key) {
      return carrier.headers().get(key);
    }
  };

  @Test
  void ignoresTheReceivedTraceOnAnUntrustedPath() {
    TextMapPropagator outside = customized(
        W3CTraceContextPropagator.getInstance(), "/in/*/events");

    assertFalse(extractFrom(outside, "/in/a/events").isValid());
    assertEquals(TRACE_ID, extractFrom(outside, "/in/a").getTraceId());
  }

  @Test
  void trustsEveryPathWhenNoneIsConfigured() {
    TextMapPropagator open = new StatelessTraceContext(Optional.empty())
        .customize(context(W3CTraceContextPropagator.getInstance()));

    assertEquals(TRACE_ID, extractFrom(open, "/in/a/events").getTraceId());
  }

  private static SpanContext extractFrom(TextMapPropagator used, String uri) {
    return Span.fromContext(
        used.extract(Context.root(), new Request(uri), REQUEST_HEADERS))
        .getSpanContext();
  }

  @Test
  void continuesTheReceivedTraceWithoutTheTraceState() {
    SpanContext received = extract(
        Map.of("traceparent", TRACEPARENT, "tracestate", "vendor=1"));

    assertEquals(TRACE_ID, received.getTraceId());
    assertTrue(received.isSampled());
    assertTrue(received.getTraceState().isEmpty());
  }

  @Test
  void ignoresTheTraceStateOfTheAdvisory() {
    SpanContext received = extract(Map.of("traceparent", TRACEPARENT,
        "tracestate", " \t".repeat(20_000)));

    assertEquals(TRACE_ID, received.getTraceId());
    assertTrue(received.getTraceState().isEmpty());
  }

  @Test
  void writesTheTraceParentOfTheCurrentSpan() {
    Context current = propagator.extract(Context.root(),
        Map.of("traceparent", TRACEPARENT), HEADERS);
    Map<String, String> sent = new HashMap<>();

    propagator.inject(current, sent, Map::put);

    assertEquals(Map.of("traceparent", TRACEPARENT), sent);
    assertTrue(propagator.fields().contains("traceparent"));
  }

  @Test
  void keepsTheOtherHeadersVisibleToThePropagator() {
    HeaderReader reader = new HeaderReader();

    customized(reader).extract(Context.root(),
        new TreeMap<>(Map.of("traceparent", TRACEPARENT, "TraceState", "a=1")),
        HEADERS);

    assertEquals(List.of("TraceState=null", "traceparent=" + TRACEPARENT),
        reader.seen);
  }

  /** Um propagador que lê cada cabeçalho que o getter mostra. */
  private static final class HeaderReader implements TextMapPropagator {

    private final List<String> seen = new ArrayList<>();

    @Override
    public Collection<String> fields() {
      return List.of();
    }

    @Override
    public <C> void inject(Context context, C carrier,
        TextMapSetter<C> setter) {
      throw new UnsupportedOperationException();
    }

    @Override
    public <C> Context extract(Context context, C carrier,
        TextMapGetter<C> getter) {
      getter.keys(carrier)
          .forEach(key -> seen.add(key + "=" + getter.get(carrier, key)));
      return context;
    }
  }

  private SpanContext extract(Map<String, String> headers) {
    return Span
        .fromContext(propagator.extract(Context.root(), headers, HEADERS))
        .getSpanContext();
  }
}
