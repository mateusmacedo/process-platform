package dev.processplatform.run.persistence;

import java.util.List;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.run.core.domain.model.EventRace;
import dev.processplatform.run.core.domain.model.RunFact.AboutRoute;
import dev.processplatform.run.core.domain.model.RunFact.EventRaceDecided;
import dev.processplatform.run.core.domain.model.RunFact.InputsReceived;
import dev.processplatform.run.core.domain.model.RunFact.RunStartTaken;
import dev.processplatform.run.core.domain.model.StartTaken;

/**
 * O corpo dos fatos do caminho que um evento abriu, a parte do
 * {@link EventBodies} que trata deles.
 */
final class RouteBodies {

  private static final String STEP = "step";
  private static final String STEP_NAME = "stepName";

  private RouteBodies() {
  }

  /** Completa o corpo, que já traz a execução, com os campos do fato. */
  static ObjectNode fill(ObjectNode body, AboutRoute fact) {
    return switch (fact) {
      case RunStartTaken taken -> start(body, taken.start());
      case InputsReceived received -> inputs(body, received.names());
      case EventRaceDecided decided -> race(body, decided.race());
    };
  }

  private static ObjectNode inputs(ObjectNode body, List<String> names) {
    ArrayNode inputs = body.putArray("inputs");
    names.forEach(inputs::add);
    return body;
  }

  private static ObjectNode start(ObjectNode body, StartTaken start) {
    body.put(STEP, start.step()).put(STEP_NAME, start.stepName());
    start.trigger().ifPresent(trigger -> body.put("trigger", trigger));
    start.eventName().ifPresent(name -> body.put("eventName", name));
    return body;
  }

  private static ObjectNode race(ObjectNode body, EventRace race) {
    branch(body, race.gateway());
    ObjectNode winner = branch(body.putObject("winner"), race.winner());
    race.winnerTrigger().ifPresent(trigger -> winner.put("trigger", trigger));
    ArrayNode lost = body.putArray("lost");
    race.lost().forEach(loser -> branch(lost.addObject(), loser));
    return body;
  }

  private static ObjectNode branch(ObjectNode node, EventRace.Branch branch) {
    return node.put(STEP, branch.step()).put(STEP_NAME, branch.stepName());
  }
}
