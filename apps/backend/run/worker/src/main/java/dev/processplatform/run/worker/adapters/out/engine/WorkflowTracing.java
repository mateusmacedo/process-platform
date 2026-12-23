package dev.processplatform.run.worker.adapters.out.engine;

import java.util.EnumSet;
import java.util.Set;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.TracerProvider;
import io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator;
import io.opentelemetry.context.propagation.TextMapPropagator;
import io.opentelemetry.opentracingshim.OpenTracingShim;
import io.opentracing.Tracer;
import io.temporal.common.interceptors.WorkerInterceptor;
import io.temporal.common.interceptors.WorkflowClientInterceptor;
import io.temporal.opentracing.OpenTracingClientInterceptor;
import io.temporal.opentracing.OpenTracingOptions;
import io.temporal.opentracing.OpenTracingWorkerInterceptor;
import io.temporal.opentracing.SpanBuilderProvider;
import io.temporal.opentracing.SpanOperationType;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Os interceptors de traces do Temporal. Sem o endereço do Collector, nenhum é
 * registrado.
 */
@ApplicationScoped
public class WorkflowTracing {

  // WHY: o interceptor oficial só se guarda do replay na saída do workflow. Na
  // entrada, cada replay abriria estes spans de novo.
  private static final Set<SpanOperationType> REPLAYED = EnumSet.of(
      SpanOperationType.RUN_WORKFLOW, SpanOperationType.HANDLE_QUERY,
      SpanOperationType.HANDLE_SIGNAL, SpanOperationType.HANDLE_UPDATE);

  private final OpenTelemetry openTelemetry;
  private final boolean disabled;

  public WorkflowTracing(OpenTelemetry openTelemetry,
      @ConfigProperty(name = "quarkus.otel.sdk.disabled") boolean disabled) {
    this.openTelemetry = openTelemetry;
    this.disabled = disabled;
  }

  public WorkflowClientInterceptor[] clientInterceptors() {
    if (disabled) {
      return new WorkflowClientInterceptor[0];
    }
    return new WorkflowClientInterceptor[]{
        new OpenTracingClientInterceptor(options())};
  }

  public WorkerInterceptor[] workerInterceptors() {
    if (disabled) {
      return new WorkerInterceptor[0];
    }
    return new WorkerInterceptor[]{
        new OpenTracingWorkerInterceptor(options())};
  }

  private OpenTracingOptions options() {
    Tracer exported = shim(
        new AnonymousTracerProvider(openTelemetry.getTracerProvider()));
    Tracer silent = shim(TracerProvider.noop());
    return OpenTracingOptions.newBuilder().setTracer(exported)
        .setSpanBuilderProvider(namedWithoutIds(silent)).build();
  }

  private static Tracer shim(TracerProvider provider) {
    TextMapPropagator onlyTraceContext = W3CTraceContextPropagator
        .getInstance();
    return OpenTracingShim.createTracerShim(provider, onlyTraceContext,
        onlyTraceContext);
  }

  // WHY: o provedor de fábrica põe o id do workflow, da execução e da
  // atividade em tags. O span do tracer silencioso não é exportado e passa o
  // contexto do pai adiante.
  private static SpanBuilderProvider namedWithoutIds(Tracer silent) {
    return (exported, context) -> {
      SpanOperationType operation = context.getSpanOperationType();
      Tracer chosen = REPLAYED.contains(operation) ? silent : exported;
      return chosen.buildSpan(
          operation.getDefaultPrefix() + ":" + context.getActionName());
    };
  }
}
