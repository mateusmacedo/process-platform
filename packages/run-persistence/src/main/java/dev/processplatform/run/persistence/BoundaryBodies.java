package dev.processplatform.run.persistence;

import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.run.core.domain.model.BoundaryRef;
import dev.processplatform.run.core.domain.model.RunFact.AboutBoundary;
import dev.processplatform.run.core.domain.model.RunFact.ActivityCancelled;
import dev.processplatform.run.core.domain.model.RunFact.BoundaryTriggered;

/**
 * O corpo dos fatos de evento de borda, a parte do {@link EventBodies} que
 * trata deles.
 */
final class BoundaryBodies {

  private static final String STEP = "step";
  private static final String STEP_NAME = "stepName";

  private BoundaryBodies() {
  }

  /** Completa o corpo, que já traz a execução, com os campos do fato. */
  static ObjectNode fill(ObjectNode body, AboutBoundary fact) {
    return switch (fact) {
      case BoundaryTriggered triggered -> triggered(body, triggered);
      case ActivityCancelled cancelled -> cancelled(body, cancelled);
    };
  }

  private static ObjectNode triggered(ObjectNode body,
      BoundaryTriggered triggered) {
    boundary(body.put(STEP, triggered.step()).put(STEP_NAME,
        triggered.stepName()), triggered.boundary())
        .put("interrupting", triggered.interrupting())
        .put("dueAt", triggered.firing().dueAt().toString())
        .put("firedAt", triggered.firing().firedAt().toString())
        .put("cancelledItems", triggered.cancelledItems());
    triggered.firing().occurrence()
        .ifPresent(occurrence -> body.put("occurrence", occurrence));
    return body;
  }

  private static ObjectNode cancelled(ObjectNode body,
      ActivityCancelled cancelled) {
    body.put("activationId", cancelled.activationId())
        .put(STEP, cancelled.step()).put(STEP_NAME, cancelled.stepName())
        .put("activityTitle", cancelled.activityTitle());
    cancelled.messageName().ifPresent(name -> body.put("messageName", name));
    cancelled.boundary().ifPresent(boundary -> boundary(body, boundary));
    return TerminationBodies.causedBy(body, cancelled.termination());
  }

  private static ObjectNode boundary(ObjectNode body, BoundaryRef boundary) {
    return body.put("exception", boundary.id())
        .put("exceptionName", boundary.name())
        .put("trigger", boundary.trigger());
  }
}
