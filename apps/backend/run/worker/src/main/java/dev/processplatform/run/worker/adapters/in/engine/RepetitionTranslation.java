package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Optional;

import dev.processplatform.process.graph.domain.model.RepetitionEnding;
import dev.processplatform.process.graph.domain.model.StepInstance;
import dev.processplatform.process.graph.domain.model.StepRepetition;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.InstanceView;

/**
 * Os efeitos da etapa que se repete na língua do {@code run-core}, a parte do
 * {@link EffectTranslation} que trata deles.
 */
final class RepetitionTranslation {

  private RepetitionTranslation() {
  }

  static InterpreterEffect effectOf(EffectView.RepetitionView view) {
    return switch (view) {
      case EffectView.RepetitionStarted(var step, var stepName, var mode, var instancesToGenerate) ->
        new InterpreterEffect.RepetitionStarted(step, stepName, modeOf(mode),
            instancesToGenerate);
      case EffectView.RepetitionEnded(var step, var stepName, var mode, var created, var completed, var terminated, var ending) ->
        new InterpreterEffect.RepetitionEnded(step, stepName, modeOf(mode),
            created, completed, terminated,
            EffectTranslation.byValue(RepetitionEnding.values(),
                RepetitionEnding::value, ending));
      case EffectView.RepetitionProblem(var step, var stepName, var expression, var message) ->
        new InterpreterEffect.RepetitionProblem(step, stepName, expression,
            message);
    };
  }

  /** Vazia na tarefa da etapa que acontece uma vez. */
  static Optional<StepInstance> instanceOf(InstanceView view) {
    return Optional.ofNullable(view)
        .map(instance -> new StepInstance(modeOf(instance.mode()),
            instance.loopCounter(), instance.instancesToGenerate(),
            instance.item()));
  }

  private static StepRepetition.Mode modeOf(String mode) {
    return EffectTranslation.byValue(StepRepetition.Mode.values(),
        StepRepetition.Mode::value, mode);
  }
}
