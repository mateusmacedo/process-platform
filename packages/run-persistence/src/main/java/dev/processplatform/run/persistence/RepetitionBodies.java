package dev.processplatform.run.persistence;

import java.util.Optional;

import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.StepInstance;
import dev.processplatform.run.core.domain.model.RunFact.AboutRepetition;
import dev.processplatform.run.core.domain.model.RunFact.RepetitionEnded;
import dev.processplatform.run.core.domain.model.RunFact.RepetitionProblem;
import dev.processplatform.run.core.domain.model.RunFact.RepetitionStarted;

/**
 * O corpo dos fatos da etapa que se repete, que ficam na execução, e a
 * instância no {@code task.dispatched.v1}.
 */
final class RepetitionBodies {

  private static final String STEP = "step";
  private static final String STEP_NAME = "stepName";
  private static final String MODE = "mode";
  private static final String INSTANCES = "instancesToGenerate";

  private RepetitionBodies() {
  }

  /** Completa o corpo, que já traz a execução, com os campos do fato. */
  static ObjectNode fill(ObjectNode body, AboutRepetition fact) {
    return switch (fact) {
      case RepetitionStarted started -> body.put(STEP, started.step())
          .put(STEP_NAME, started.stepName()).put(MODE, started.mode())
          .put(INSTANCES, started.instancesToGenerate());
      case RepetitionEnded ended -> body.put(STEP, ended.step())
          .put(STEP_NAME, ended.stepName()).put(MODE, ended.mode())
          .put("created", ended.created()).put("completed", ended.completed())
          .put("terminated", ended.terminated())
          .put("ending", ended.ending());
      case RepetitionProblem problem -> body.put(STEP, problem.step())
          .put(STEP_NAME, problem.stepName())
          .put("expression", problem.expression())
          .put("message", problem.message());
    };
  }

  /** Só a tarefa da etapa que se repete leva a instância. */
  static void write(ObjectNode body, Optional<StepInstance> instance) {
    instance.ifPresent(found -> {
      ObjectNode target = body.putObject("repetition")
          .put(MODE, found.mode().value())
          .put("loopCounter", found.loopCounter())
          .put(INSTANCES, found.instancesToGenerate());
      if (found.item() != null) {
        target.set("item", JsonText.tree(found.item()));
      }
    });
  }
}
