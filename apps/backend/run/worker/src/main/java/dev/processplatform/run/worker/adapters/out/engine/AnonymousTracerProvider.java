package dev.processplatform.run.worker.adapters.out.engine;

import java.util.concurrent.TimeUnit;

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanBuilder;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.api.trace.TracerProvider;
import io.opentelemetry.context.Context;

/**
 * Spans que só levam nome, pai e resultado: atributos, eventos, links e a
 * descrição do status são descartados.
 *
 * <p>
 * WHY: o interceptor do Temporal grava num evento a mensagem e a pilha do erro,
 * que podem citar ids e dados.
 */
record AnonymousTracerProvider(TracerProvider delegate)
    implements
      TracerProvider {

  @Override
  public Tracer get(String instrumentationScopeName) {
    return anonymous(delegate.get(instrumentationScopeName));
  }

  @Override
  public Tracer get(String instrumentationScopeName,
      String instrumentationScopeVersion) {
    return anonymous(delegate.get(instrumentationScopeName,
        instrumentationScopeVersion));
  }

  private static Tracer anonymous(Tracer tracer) {
    return name -> new Builder(tracer.spanBuilder(name));
  }

  private record Builder(SpanBuilder delegate) implements SpanBuilder {

    @Override
    public SpanBuilder setParent(Context context) {
      delegate.setParent(context);
      return this;
    }

    @Override
    public SpanBuilder setNoParent() {
      delegate.setNoParent();
      return this;
    }

    @Override
    public SpanBuilder addLink(SpanContext spanContext) {
      return this;
    }

    @Override
    public SpanBuilder addLink(SpanContext spanContext,
        Attributes attributes) {
      return this;
    }

    @Override
    public SpanBuilder setAttribute(String key, String value) {
      return this;
    }

    @Override
    public SpanBuilder setAttribute(String key, long value) {
      return this;
    }

    @Override
    public SpanBuilder setAttribute(String key, double value) {
      return this;
    }

    @Override
    public SpanBuilder setAttribute(String key, boolean value) {
      return this;
    }

    @Override
    public <T> SpanBuilder setAttribute(AttributeKey<T> key, T value) {
      return this;
    }

    @Override
    public SpanBuilder setSpanKind(SpanKind spanKind) {
      delegate.setSpanKind(spanKind);
      return this;
    }

    @Override
    public SpanBuilder setStartTimestamp(long startTimestamp,
        TimeUnit unit) {
      delegate.setStartTimestamp(startTimestamp, unit);
      return this;
    }

    @Override
    public Span startSpan() {
      return new Anonymous(delegate.startSpan());
    }
  }

  private record Anonymous(Span delegate) implements Span {

    @Override
    public <T> Span setAttribute(AttributeKey<T> key, T value) {
      return this;
    }

    @Override
    public Span addEvent(String name, Attributes attributes) {
      return this;
    }

    @Override
    public Span addEvent(String name, Attributes attributes, long timestamp,
        TimeUnit unit) {
      return this;
    }

    @Override
    public Span setStatus(StatusCode statusCode, String description) {
      delegate.setStatus(statusCode);
      return this;
    }

    @Override
    public Span recordException(Throwable exception,
        Attributes additionalAttributes) {
      return this;
    }

    @Override
    public Span updateName(String name) {
      delegate.updateName(name);
      return this;
    }

    @Override
    public void end() {
      delegate.end();
    }

    @Override
    public void end(long timestamp, TimeUnit unit) {
      delegate.end(timestamp, unit);
    }

    @Override
    public SpanContext getSpanContext() {
      return delegate.getSpanContext();
    }

    @Override
    public boolean isRecording() {
      return delegate.isRecording();
    }
  }
}
