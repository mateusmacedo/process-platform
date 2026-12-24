package dev.processplatform.outbox;

import java.util.Optional;

import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanBuilder;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.Scope;

/**
 * O span de uma mensagem publicada ou consumida (ADR 0055): raiz de um trace
 * próprio, com um link sem atributo para quem gravou o fato. O nome leva só
 * tipo dos contratos ou comando que o próprio serviço declara, e nenhum id ou
 * conteúdo entra no span. Sem o SDK, nada é registrado.
 */
public final class MessageSpan implements AutoCloseable {

  private static final String INSTRUMENTATION = "dev.processplatform.outbox";
  private static final String ERROR_TYPE = "error.type";
  private static final String UNKNOWN_TYPE = "unknown";

  private final Span span;
  private final Scope scope;

  private MessageSpan(Span span, Scope scope) {
    this.span = span;
    this.scope = scope;
  }

  public static MessageSpan publish(String type, Optional<String> origin) {
    return publish(type, origin, Messages.withSchemas());
  }

  /** O tipo que {@code messages} não publica sai como desconhecido. */
  public static MessageSpan publish(String type, Optional<String> origin,
      Messages messages) {
    return open("publish " + listed(type, messages), SpanKind.PRODUCER,
        origin);
  }

  public static MessageSpan process(String type, Optional<String> origin) {
    return process(type, origin, Messages.withSchemas());
  }

  /** O tipo que {@code messages} não publica sai como desconhecido. */
  public static MessageSpan process(String type, Optional<String> origin,
      Messages messages) {
    return open("process " + listed(type, messages), SpanKind.CONSUMER,
        origin);
  }

  public static MessageSpan processWebhookDelivery(Optional<String> origin) {
    return open("process webhook delivery", SpanKind.CONSUMER, origin);
  }

  /**
   * Para o registro que o consumidor não trata, que não abre trace. WHY: o
   * provedor de propagação do Quarkus não anexa contexto quando nada foi
   * capturado, e o trabalho assíncrono herdaria o que ficou na thread do
   * cliente; a raiz anexada é capturada e limpa a thread.
   */
  public static MessageSpan none() {
    return new MessageSpan(Span.getInvalid(), Context.root().makeCurrent());
  }

  public void failed(Throwable failure) {
    failed(failure.getClass().getName());
  }

  /**
   * NOTE: só a classe do erro, sem {@code recordException}, cuja mensagem pode
   * levar dado.
   */
  public void failed(String errorType) {
    span.setStatus(StatusCode.ERROR);
    span.setAttribute(ERROR_TYPE, errorType);
  }

  @Override
  public void close() {
    scope.close();
    span.end();
  }

  private static String listed(String type, Messages messages) {
    return messages.published(type) ? type : UNKNOWN_TYPE;
  }

  /**
   * WHY: o tracer é pedido a cada span, porque guardá-lo antes de o Quarkus
   * registrar o SDK deixaria a aplicação sem traces.
   */
  private static MessageSpan open(String name, SpanKind kind,
      Optional<String> origin) {
    SpanBuilder builder = GlobalOpenTelemetry.getOrNoop()
        .getTracer(INSTRUMENTATION).spanBuilder(name).setSpanKind(kind)
        .setNoParent();
    origin.flatMap(TraceParent::spanContextOf).ifPresent(builder::addLink);
    Span span = builder.startSpan();
    return new MessageSpan(span, span.makeCurrent());
  }
}
