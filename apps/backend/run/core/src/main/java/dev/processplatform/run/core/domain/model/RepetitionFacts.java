package dev.processplatform.run.core.domain.model;

import dev.processplatform.run.core.domain.model.InterpreterEffect.RepetitionEffect;
import dev.processplatform.run.core.domain.model.InterpreterEffect.RepetitionEnded;
import dev.processplatform.run.core.domain.model.InterpreterEffect.RepetitionProblem;
import dev.processplatform.run.core.domain.model.InterpreterEffect.RepetitionStarted;

/**
 * A linha do tempo da etapa que se repete: quando começou, quando acabou e a
 * expressão que não se calculou.
 */
final class RepetitionFacts {

  private RepetitionFacts() {
  }

  static RunFact of(RepetitionEffect effect, Occurrence occurrence) {
    return switch (effect) {
      case RepetitionStarted(var step, var stepName, var mode, var instancesToGenerate) ->
        new RunFact.RepetitionStarted(occurrence, step, stepName, mode.value(),
            instancesToGenerate);
      case RepetitionEnded(var step, var stepName, var mode, var created, var completed, var terminated, var ending) ->
        new RunFact.RepetitionEnded(occurrence, step, stepName, mode.value(),
            created, completed, terminated, ending.value());
      case RepetitionProblem(var step, var stepName, var expression, var message) ->
        new RunFact.RepetitionProblem(occurrence, step, stepName, expression,
            message);
    };
  }
}
