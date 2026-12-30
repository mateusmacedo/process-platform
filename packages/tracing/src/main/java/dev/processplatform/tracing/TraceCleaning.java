package dev.processplatform.tracing;

import io.opentelemetry.sdk.autoconfigure.AutoConfiguredOpenTelemetrySdkBuilder;
import io.quarkus.opentelemetry.runtime.AutoConfiguredOpenTelemetrySdkBuilderCustomizer;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

/**
 * Põe a limpeza do span antes do exportador OTLP de toda aplicação que leva a
 * lib.
 *
 * <p>
 * WHY: decora o exportador em vez de produzir outro, porque um bean
 * {@code SpanExporter} próprio desligaria o OTLP padrão do Quarkus.
 */
@ApplicationScoped
public class TraceCleaning
    implements
      AutoConfiguredOpenTelemetrySdkBuilderCustomizer {

  private static final Logger LOG = Logger.getLogger(TraceCleaning.class);

  @Override
  public void customize(AutoConfiguredOpenTelemetrySdkBuilder builder) {
    LOG.infof("trace_cleaning_enabled attributes=%d",
        SpanCleaning.attributes());
    builder.addSpanExporterCustomizer(
        (exporter, config) -> new CleaningSpanExporter(exporter));
  }
}
