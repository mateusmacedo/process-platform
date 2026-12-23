package dev.processplatform.tracing;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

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

  private static TextMapPropagator customized(TextMapPropagator received) {
    return new StatelessTraceContext()
        .customize(new TextMapPropagatorCustomizer.Context() {
          @Override
          public TextMapPropagator propagator() {
            return received;
          }

          @Override
          public ConfigProperties otelConfigProperties() {
            return null;
          }
        });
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
