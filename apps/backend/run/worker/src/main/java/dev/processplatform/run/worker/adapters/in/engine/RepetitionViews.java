package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;

import org.slf4j.Logger;

import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.RepetitionEnding;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.StepInstance;
import dev.processplatform.process.graph.domain.model.StepRepetition;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.InstanceView;

/**
 * A tarefa humana e a aprovação que se repetem (ADR 0041) na forma que o
 * workflow projeta: o começo e o fim da repetição, a instância de cada tarefa,
 * a instância que a condição de conclusão dispensou e o incidente da repetição
 * que não começou.
 */
final class RepetitionViews {

  static final String INPUT_ERROR = "repetition_input_error";
  static final String COMPLETION_CONDITION = InterpreterEffect.StepWithdrawn.Reason.COMPLETION_CONDITION
      .value();

  private RepetitionViews() {
  }

  /**
   * O que o efeito mostra na projeção do passo. A repetição que não começou
   * para a ficha num incidente; a ficha que o mesmo passo já tirou, por uma
   * borda interruptiva, não abre nada.
   */
  static List<EffectView> of(RunEffect.RepetitionEffect effect,
      List<RunOpenStep> open, Incidents incidents) {
    return switch (effect) {
      case RunEffect.RepetitionStarted(String step, String name, StepRepetition.Mode mode, int instances) ->
        List.of(new EffectView.RepetitionStarted(step,
            EffectViews.nameOr(name, step), mode.value(), instances));
      case RunEffect.RepetitionEnded ended ->
        List.of(new EffectView.RepetitionEnded(ended.step(),
            EffectViews.nameOr(ended.name(), ended.step()),
            ended.mode().value(), ended.created(), ended.completed(),
            ended.terminated(), ended.ending().value()));
      case RunEffect.RepetitionProblem(String step, String name, String expression, String message) ->
        List.of(new EffectView.RepetitionProblem(step,
            EffectViews.nameOr(name, step), expression, message));
      case RunEffect.RepetitionStopped stopped -> open.stream()
          .filter(step -> step.token().equals(stopped.token())).findFirst()
          .map(step -> List.of(incidentOf(step, stopped, incidents)))
          .orElse(List.of());
    };
  }

  /**
   * Uma linha para a condição que não se calculou; a mensagem do motor de
   * expressões pode citar um valor e por isso fica só na linha do tempo.
   */
  static void report(Logger log, String runId, String operation,
      RunEffect.RepetitionEffect effect) {
    if (effect instanceof RunEffect.RepetitionProblem problem) {
      log.warn("Expressão da repetição não se calculou; a repetição segue"
          + " run={} etapa={} campo={} operação={}", runId, problem.step(),
          NodeField.REPETITION.jsonName(), operation);
    }
  }

  /** A instância na tarefa da etapa que se repete; {@code null} nas outras. */
  static InstanceView instanceOf(StepInstance instance) {
    return instance == null
        ? null
        : new InstanceView(instance.mode().value(), instance.loopCounter(),
            instance.instancesToGenerate(), instance.item());
  }

  /** Se a condição de conclusão valeu no passo e dispensou a instância. */
  static boolean dismisses(List<RunEffect> effects, RunOpenStep step) {
    return effects.stream()
        .anyMatch(effect -> effect instanceof RunEffect.RepetitionEnded ended
            && ended.ending() == RepetitionEnding.COMPLETION_CONDITION
            && ended.withdrawn().contains(step.token()));
  }

  static EffectView dismissed(RunOpenStep step) {
    return new EffectView.StepWithdrawn(step.token(), step.step(),
        EffectViews.nameOr(step.name(), step.step()), COMPLETION_CONDITION);
  }

  /** Não há etapa para preencher, só mandar calcular a origem de novo. */
  private static EffectView incidentOf(RunOpenStep step,
      RunEffect.RepetitionStopped stopped, Incidents incidents) {
    return new EffectView.IncidentOpened(step.token(),
        incidents.openOnStoppedRepetition(step, stopped.origin()),
        step.step(), EffectViews.nameOr(step.name(), step.step()),
        Incident.Cause.REPETITION_INPUT.value(), null, null,
        new EffectView.DetailView(INPUT_ERROR, stopped.message()));
  }
}
