package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;

import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.ProcessRun;
import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;

/**
 * O span da execução inteira, do início ao encerramento, no trace em que ela
 * começou (ADR 0056): {@code run completed}, {@code run failed} ou
 * {@code run cancelled}.
 *
 * <p>
 * WHY: quem o emite é a atividade que grava o encerramento, com os instantes da
 * própria execução, e não o workflow, em que o replay o repetiria. Como os
 * outros spans do motor, ele não leva id nem dado.
 */
final class RunSpan {

  private static final String INSTRUMENTATION = "dev.processplatform.run.worker";

  private RunSpan() {
  }

  /** Emite o span quando a projeção é a que termina a execução. */
  static void ofFinished(List<EffectView> effects, ProcessRun run) {
    if (effects.stream().anyMatch(EffectView.Finished.class::isInstance)) {
      ofClosed(run);
    }
  }

  /** Emite o span da execução que acaba de encerrar; aberta, nada. */
  static void ofClosed(ProcessRun run) {
    run.closing().ifPresent(closing -> {
      Span span = GlobalOpenTelemetry.getOrNoop().getTracer(INSTRUMENTATION)
          .spanBuilder("run " + closing.cause().value())
          .setStartTimestamp(run.startedAt()).startSpan();
      if (closing.cause() == Closing.Cause.FAILED) {
        span.setStatus(StatusCode.ERROR);
      }
      span.end(closing.at());
    });
  }
}
