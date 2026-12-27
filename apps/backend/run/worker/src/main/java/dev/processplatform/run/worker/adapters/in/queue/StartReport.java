package dev.processplatform.run.worker.adapters.in.queue;

import java.util.Map;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.run.core.domain.model.MessageStart;
import dev.processplatform.run.core.domain.model.RecordedStart;
import dev.processplatform.run.core.domain.model.StartFiring;
import dev.processplatform.run.core.domain.model.StartKeyHolder;
import dev.processplatform.run.core.domain.model.StartOccurrence;
import dev.processplatform.run.core.domain.model.StartRefusal;
import dev.processplatform.run.core.domain.model.StartResult;

/**
 * No que deu cada ocorrência de Início por sinal ou por mensagem: a linha e a
 * medida ({@code StartOccurrences}, EMF). As do tempo são do
 * {@code TimerStartReport}.
 *
 * <p>
 * NOTE: a recusa é um aviso, e o motivo dela também aparece no vínculo. A linha
 * e a medida levam nomes, ids e contagens; os valores da carga e os das chaves
 * de correlação nunca.
 */
final class StartReport {

  private static final Logger LOG = Logger.getLogger(StartReport.class);

  private final MetricLines metrics;

  StartReport(MetricLines metrics) {
    this.metrics = metrics;
  }

  /** O Início que a mensagem fez ocorrer, agora ou numa entrega anterior. */
  void register(InboxMessage message, String messageName, MessageStart start) {
    start.firing().ifPresent(firing -> register(message, messageName, firing));
    start.earlier().ifPresent(earlier -> repeated(message, earlier));
  }

  void register(InboxMessage message, String eventName, StartFiring firing) {
    LogContext.during(message.logFields(),
        () -> tell(message, eventName, firing));
    if (firing.result() != StartResult.HELD) {
      count(message, firing.occurrence().start().trigger(), firing.result());
    }
  }

  private static void tell(InboxMessage message, String eventName,
      StartFiring firing) {
    if (firing.refusal().isPresent()) {
      refused(message, eventName, firing.occurrence(), firing.refusal().get());
    } else if (firing.holder().isPresent()) {
      held(message, eventName, firing.occurrence(), firing.holder().get());
    } else {
      fired(message, eventName, firing);
    }
  }

  private static void fired(InboxMessage message, String eventName,
      StartFiring firing) {
    StartOccurrence occurrence = firing.occurrence();
    String run = firing.run().orElseThrow().value();
    LOG.infof("Ocorrência de Início: vínculo=%s versão=%d nó=%s gatilho=%s"
        + " evento=%s occurrenceId=%s resultado=%s run=%s eventId=%s",
        occurrence.binding().binding().key(),
        occurrence.binding().binding().version(), occurrence.start().node(),
        occurrence.start().trigger().value(), eventName, occurrence.id(),
        firing.result().value(), run, message.eventId());
  }

  private static void refused(InboxMessage message, String eventName,
      StartOccurrence occurrence, StartRefusal refusal) {
    LOG.warnf("Ocorrência de Início recusada: vínculo=%s versão=%d nó=%s"
        + " gatilho=%s evento=%s occurrenceId=%s resultado=%s motivo=%s"
        + " profundidade=%d processo=%s versãoDoProcesso=%d eventId=%s",
        occurrence.binding().binding().key(),
        occurrence.binding().binding().version(), occurrence.start().node(),
        occurrence.start().trigger().value(), eventName, occurrence.id(),
        StartResult.REFUSED.value(), refusal.value(),
        occurrence.chain().depth(), occurrence.binding().process().processId(),
        occurrence.binding().process().version(), message.eventId());
  }

  /** NOTE: a ocorrência não houve, e por isso ela não entra na medida. */
  private static void held(InboxMessage message, String eventName,
      StartOccurrence occurrence, StartKeyHolder holder) {
    LOG.infof("Início não disparado: outra execução já tem a chave de"
        + " correlação vínculo=%s nó=%s evento=%s occurrenceId=%s chave=%s"
        + " run=%s desde=%s eventId=%s", occurrence.binding().binding().key(),
        occurrence.start().node(), eventName, occurrence.id(),
        holder.key().name(), holder.run().value(), holder.since(),
        message.eventId());
  }

  private void repeated(InboxMessage message, RecordedStart earlier) {
    LogContext.during(message.logFields(),
        () -> LOG.infof("Ocorrência de Início repetida: gatilho=%s"
            + " occurrenceId=%s resultado=%s run=%s eventId=%s",
            EventDefinition.Type.MESSAGE.value(), earlier.occurrenceId(),
            StartResult.REPEATED.value(), earlier.run().value(),
            message.eventId()));
    count(message, EventDefinition.Type.MESSAGE, StartResult.REPEATED);
  }

  private void count(InboxMessage message, EventDefinition.Type trigger,
      StartResult result) {
    metrics.count(MetricLines.START_OCCURRENCES, 1, Map.of("trigger",
        trigger.value(), "result", result.value(), "workspaceId",
        message.workspaceId()));
  }
}
