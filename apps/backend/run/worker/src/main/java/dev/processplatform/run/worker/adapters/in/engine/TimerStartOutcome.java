package dev.processplatform.run.worker.adapters.in.engine;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartFiring;
import dev.processplatform.run.core.domain.model.StartRefusal;

/**
 * No que deu um disparo do Início por tempo: o resultado, a execução pedida e o
 * motivo da recusa. O {@code result} falta quando o vínculo não tem mais este
 * Início com este agendamento.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TimerStartOutcome(String result, String startedRun,
    String refusal) {

  static TimerStartOutcome of(StartFiring firing) {
    return new TimerStartOutcome(firing.result().value(),
        firing.run().map(RunId::value).orElse(null),
        firing.refusal().map(StartRefusal::value).orElse(null));
  }

  /** O vínculo não tem mais o Início. */
  static TimerStartOutcome unsubscribed() {
    return new TimerStartOutcome(null, null, null);
  }

  boolean lacksSubscription() {
    return result == null;
  }
}
