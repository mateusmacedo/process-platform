package dev.processplatform.tracing;

import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.jboss.logging.Logger;

/**
 * Entrega ao exportador só spans limpos.
 *
 * <p>
 * WHY: o span cuja limpeza falha é descartado, e nunca sai como chegou; o
 * pedido que o gerou não é afetado, porque o envio é em lote e à parte.
 */
class CleaningSpanExporter implements SpanExporter {

  private static final Logger LOG = Logger
      .getLogger(CleaningSpanExporter.class);

  private final SpanExporter exporter;

  CleaningSpanExporter(SpanExporter exporter) {
    this.exporter = exporter;
  }

  // WHY: só a classe da exceção vai ao log, uma vez por lote, porque a mensagem
  // pode citar o conteúdo do span.
  @Override
  public CompletableResultCode export(Collection<SpanData> spans) {
    List<SpanData> cleaned = new ArrayList<>(spans.size());
    String cause = null;
    for (SpanData span : spans) {
      try {
        cleaned.add(SpanCleaning.clean(span));
      } catch (RuntimeException failure) {
        cause = failure.getClass().getName();
      }
    }
    int dropped = spans.size() - cleaned.size();
    if (dropped > 0) {
      LOG.warnf("span_cleaning_failed dropped=%d cause=%s", dropped, cause);
    }
    if (dropped > 0 && cleaned.isEmpty()) {
      return CompletableResultCode.ofFailure();
    }
    return exporter.export(cleaned);
  }

  @Override
  public CompletableResultCode flush() {
    return exporter.flush();
  }

  @Override
  public CompletableResultCode shutdown() {
    return exporter.shutdown();
  }
}
