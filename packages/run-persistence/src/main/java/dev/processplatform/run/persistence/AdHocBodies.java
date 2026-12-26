package dev.processplatform.run.persistence;

import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.run.core.domain.model.RunFact.AboutAdHocActivity;
import dev.processplatform.run.core.domain.model.RunFact.AdHocActivityCancelRequested;
import dev.processplatform.run.core.domain.model.RunFact.AdHocActivityRejected;
import dev.processplatform.run.core.domain.model.RunFact.AdHocActivityRequested;

/**
 * O corpo dos fatos dos pedidos sobre uma tarefa avulsa; os dois pedidos são
 * também a mensagem que os leva ao worker, nos contratos
 * {@code run.ad-hoc-activity-requested.v1} e
 * {@code run.ad-hoc-activity-cancel-requested.v1}.
 */
final class AdHocBodies {

  private static final String REQUEST = "requestId";
  private static final String ACTIVATION = "activationId";
  private static final String NAME = "name";

  private AdHocBodies() {
  }

  /** Completa o corpo, que já traz a execução, com os campos do fato. */
  static ObjectNode fill(ObjectNode body, AboutAdHocActivity fact) {
    body.put(REQUEST, fact.requestId());
    return switch (fact) {
      case AdHocActivityRequested requested -> requested(body, requested);
      case AdHocActivityCancelRequested requested -> body.put(ACTIVATION,
          requested.activationId());
      case AdHocActivityRejected rejected -> rejected(body, rejected);
    };
  }

  private static ObjectNode requested(ObjectNode body,
      AdHocActivityRequested requested) {
    body.put(NAME, requested.name());
    requested.instructions().ifPresent(text -> body.put("instructions", text));
    requested.dueAt().ifPresent(due -> body.put("dueAt", due.toString()));
    TaskCandidateBodies.write(body, requested.candidates());
    return body;
  }

  private static ObjectNode rejected(ObjectNode body,
      AdHocActivityRejected rejected) {
    rejected.name().ifPresent(name -> body.put(NAME, name));
    rejected.activationId().ifPresent(id -> body.put(ACTIVATION, id));
    return body.put("reason", rejected.reason());
  }
}
