package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;
import java.util.function.Supplier;

import org.slf4j.Logger;

import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunOpenStep;

/**
 * A linha da falha de uma etapa que a borda de erro capturou.
 *
 * <p>
 * WHY: a falha capturada não abre incidente; sem a linha, o log não diz por que
 * a execução mudou de caminho. O erro que um fim de erro lança fica de fora,
 * porque o desenho o prevê e ele não é uma falha.
 */
final class CaughtErrors {

  private static final String ACTIVITY = "activity";
  private static final String SCRIPT = "script";
  private static final String NO_ACTIVATION = "-";

  private final Logger log;
  private final String run;
  private final String operation;

  CaughtErrors(Logger log, String run, String operation) {
    this.log = log;
    this.run = run;
    this.operation = operation;
  }

  /** {@code open} são as etapas abertas antes do passo que deu os efeitos. */
  void warn(List<RunEffect> effects, RunLevel plan,
      Supplier<List<RunOpenStep>> open) {
    RunEffect.ErrorThrown last = null;
    for (RunEffect effect : effects) {
      if (effect instanceof RunEffect.ErrorThrown thrown) {
        last = thrown;
      } else if (effect instanceof RunEffect.ErrorCaught caught
          && last != null
          && last.origin() == RunEffect.ErrorOrigin.ACTIVITY) {
        warn(last, caught, originOf(last, plan), open.get());
      }
    }
  }

  private void warn(RunEffect.ErrorThrown thrown, RunEffect.ErrorCaught caught,
      String origin, List<RunOpenStep> open) {
    String activation = open.stream()
        .filter(step -> step.step().equals(thrown.step()))
        .map(RunOpenStep::token).findFirst().orElse(NO_ACTIVATION);
    log.warn("Erro da etapa seguiu pela borda run={} etapa={} ativação={}"
        + " origem={} código={} borda={} operação={}", run, thrown.step(),
        activation, origin, thrown.errorCode(), caught.exception(),
        operation);
  }

  private static String originOf(RunEffect.ErrorThrown thrown,
      RunLevel plan) {
    return plan.stepAt(thrown.step())
        .filter(step -> step.kind() == NodeKind.SCRIPT_TASK).isPresent()
            ? SCRIPT
            : ACTIVITY;
  }
}
