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
      case RepetitionStarted started -> new RunFact.RepetitionStarted(
          occurrence, started.step(), started.stepName(),
          started.mode().value(), started.instancesToGenerate());
      case RepetitionEnded ended -> new RunFact.RepetitionEnded(occurrence,
          ended.step(), ended.stepName(), ended.mode().value(),
          ended.created(), ended.completed(), ended.terminated(),
          ended.ending().value());
      case RepetitionProblem problem -> new RunFact.RepetitionProblem(
          occurrence, problem.step(), problem.stepName(),
          problem.expression(), problem.message());
    };
  }
}
