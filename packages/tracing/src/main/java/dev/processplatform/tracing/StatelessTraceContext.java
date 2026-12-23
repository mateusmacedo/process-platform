package dev.processplatform.tracing;

import io.opentelemetry.context.propagation.TextMapGetter;
import io.opentelemetry.context.propagation.TextMapPropagator;
import io.opentelemetry.context.propagation.TextMapSetter;
import io.quarkus.opentelemetry.runtime.propagation.TextMapPropagatorCustomizer;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Collection;

/**
 * Continua o trace recebido sem o {@code tracestate}.
 *
 * <p>
 * WHY: o parse dele na {@code opentelemetry-api} 1.62.0 tem a falha
 * GHSA-ccrj-gw8r-854m, e nada na plataforma o usa.
 */
@ApplicationScoped
public class StatelessTraceContext implements TextMapPropagatorCustomizer {

  @Override
  public TextMapPropagator customize(
      TextMapPropagatorCustomizer.Context context) {
    return new WithoutTraceState(context.propagator());
  }

  private record WithoutTraceState(TextMapPropagator delegate)
      implements
        TextMapPropagator {

    @Override
    public Collection<String> fields() {
      return delegate.fields();
    }

    @Override
    public <C> void inject(io.opentelemetry.context.Context context, C carrier,
        TextMapSetter<C> setter) {
      delegate.inject(context, carrier, setter);
    }

    @Override
    public <C> io.opentelemetry.context.Context extract(
        io.opentelemetry.context.Context context, C carrier,
        TextMapGetter<C> getter) {
      return delegate.extract(context, carrier,
          new HiddenTraceState<>(getter));
    }
  }

  private record HiddenTraceState<C>(TextMapGetter<C> getter)
      implements
        TextMapGetter<C> {

    @Override
    public Iterable<String> keys(C carrier) {
      return getter.keys(carrier);
    }

    @Override
    public String get(C carrier, String key) {
      return "tracestate".equalsIgnoreCase(key)
          ? null
          : getter.get(carrier, key);
    }
  }
}
