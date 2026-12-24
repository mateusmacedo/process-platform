package dev.processplatform.run.worker.adapters.in.queue;

import java.util.Map;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.application.service.BroadcastSignal;

/**
 * O alcance de cada difusão de sinal ({@code SignalBroadcastReach}, EMF): as
 * execuções que receberam a entrega, também quando nenhuma escutava.
 *
 * <p>
 * WHY: nada impede dois processos de lançarem sinais um para o outro sem fim
 * (ADR 0057); a medida, por workspace e nome do sinal, é onde isso aparece.
 */
final class SignalReach {

  static final String FROM_RUN = "run";
  static final String FROM_INTEGRATION = "integration";

  private final MetricLines metrics;

  SignalReach(MetricLines metrics) {
    this.metrics = metrics;
  }

  void measure(InboxMessage message, String origin, String signalName,
      BroadcastSignal.Reach reach) {
    metrics.count(MetricLines.SIGNAL_BROADCAST_REACH, reach.received().size(),
        Map.of("workspaceId", message.workspaceId(), "origin", origin,
            "signalName", signalName, "subscribed",
            String.valueOf(reach.subscribed())));
  }
}
