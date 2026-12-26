package dev.processplatform.run.persistence;

import java.util.Optional;

import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.run.core.domain.model.RunFact.ScopeTerminated;
import dev.processplatform.run.core.domain.model.TerminatedScope;
import dev.processplatform.run.core.domain.model.Termination;

/**
 * O corpo do término de um nível, a parte do {@link EventBodies} que trata
 * dele, e o Fim de término nos fatos que ele causou.
 */
final class TerminationBodies {

  private static final String STEP = "step";

  private TerminationBodies() {
  }

  /** Completa o corpo, que já traz a execução, com os campos do término. */
  static ObjectNode fill(ObjectNode body, ScopeTerminated terminated) {
    TerminatedScope scope = terminated.scope();
    body.put("level", scope.level());
    scope.subprocess().ifPresent(subprocess -> body
        .put("scope", subprocess.step()).put("scopeName", subprocess.name()));
    return body.put(STEP, terminated.by().step())
        .put("stepName", terminated.by().name())
        .put("cancelledSteps", scope.cancelledSteps())
        .put("cancelledItems", scope.cancelledItems())
        .put("cancelledActivities", scope.cancelledActivities())
        .put("droppedArrivals", scope.droppedArrivals());
  }

  /** Diz qual Fim de término causou o fato, quando foi um. */
  static ObjectNode causedBy(ObjectNode body,
      Optional<Termination> termination) {
    termination.ifPresent(by -> body.putObject("termination")
        .put(STEP, by.step()).put("name", by.name()));
    return body;
  }
}
