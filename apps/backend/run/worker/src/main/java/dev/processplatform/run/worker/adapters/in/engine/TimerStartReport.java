package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.run.core.domain.model.StartClock;
import dev.processplatform.run.core.domain.model.StartResult;
import io.temporal.workflow.Workflow;

/**
 * As linhas e as medidas do agendamento de um Início por tempo: cada ocorrência
 * ({@code StartOccurrences} e {@code TimerFireDelay}, EMF), os disparos
 * atrasados e o encerramento.
 *
 * <p>
 * WHY: saem pelo {@code Workflow.getLogger}, que cala no replay, com a hora do
 * workflow; a atividade, refeita depois de uma queda, contaria a mesma
 * ocorrência duas vezes.
 */
final class TimerStartReport {

  private static final String TRIGGER = EventDefinition.Type.TIMER.value();

  private final Logger log = Workflow.getLogger(TimerStartReport.class);
  private final WorkflowMeasures measures = new WorkflowMeasures();

  /**
   * A ocorrência e no que ela deu. NOTE: a recusa é um aviso, porque ninguém
   * mais a espera; o motivo dela também aparece no vínculo.
   */
  void occurred(TimerStartInput timer, Instant at, TimerStartOutcome outcome,
      Duration delay) {
    String occurrence = timer.occurrenceIdAt(at);
    long late = Math.max(0, delay.toMillis());
    if (StartResult.REFUSED.value().equals(outcome.result())) {
      log.warn("Ocorrência de Início recusada vínculo={} versão={} nó={}"
          + " gatilho={} occurrenceId={} resultado={} motivo={} processo={}"
          + " versãoDoProcesso={} atraso={}ms", timer.bindingKey(),
          timer.bindingVersion(), timer.nodeId(), TRIGGER, occurrence,
          outcome.result(), outcome.refusal(), timer.processId(),
          timer.processVersion(), late);
    } else {
      log.info("Ocorrência de Início vínculo={} versão={} nó={} gatilho={}"
          + " occurrenceId={} resultado={} run={} atraso={}ms",
          timer.bindingKey(), timer.bindingVersion(), timer.nodeId(), TRIGGER,
          occurrence, outcome.result(), outcome.startedRun(), late);
    }
    measures.startOccurred(timer.workspaceId(), TRIGGER, outcome.result(),
        delay);
  }

  /** Os disparos que venceram com o agendamento parado, numa linha só. */
  void overdue(TimerStartInput timer, StartClock.Overdue overdue) {
    log.warn("Disparos de Início atrasados; eles saem agora, um a um, na ordem"
        + " vínculo={} versão={} nó={} quantidade={} instantes={}",
        timer.bindingKey(), timer.bindingVersion(), timer.nodeId(),
        overdue.count(), overdue.earliest());
  }

  void ended(TimerStartInput timer, String reason) {
    log.info("Agendamento de Início encerrado vínculo={} versão={} nó={}"
        + " motivo={} ocorrências={}", timer.bindingKey(),
        timer.bindingVersion(), timer.nodeId(), reason, timer.occurrences());
  }
}
