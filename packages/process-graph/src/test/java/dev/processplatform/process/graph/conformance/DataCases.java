package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.conformance.ConformanceFixtures.branched;
import static dev.processplatform.process.graph.conformance.ConformanceFixtures.chain;
import static dev.processplatform.process.graph.conformance.ConformanceFixtures.planWithActivities;
import static dev.processplatform.process.graph.conformance.ConformanceFixtures.recording;
import static dev.processplatform.process.graph.conformance.ConformanceFixtures.waitingForAMessage;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.branch;
import static dev.processplatform.process.graph.domain.model.RunGraphs.gateway;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestActivities.EMAIL_SEND;
import static dev.processplatform.process.graph.domain.model.TestActivities.block;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.ActivityBlocks;
import dev.processplatform.process.graph.domain.model.ActivityInput;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.model.StepField;

final class DataCases {

  private DataCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("03:03-008",
            "A condição em texto livre não roda: a decisão espera uma pessoa",
            DataCases::leavesATextualConditionToAPerson),
        new ConformanceCase("07:07-097",
            "A mensagem é montada com os dados das etapas anteriores",
            DataCases::buildsTheMessageFromTheDataOfTheProcess),
        new ConformanceCase("10:10-025",
            "A mensagem recebida não leva conteúdo para o processo",
            DataCases::keepsNoContentOfTheReceivedMessage));
  }

  private static void leavesATextualConditionToAPerson() {
    List<String> evaluated = new ArrayList<>();
    ScriptedExpressions rules = new ScriptedExpressions();
    recording(rules, evaluated, "valor acima do limite", true);
    recording(rules, evaluated, "qualquer outro caso", true);
    Node manual = gateway("d", NodeKind.DECISION,
        branch("a", "valor acima do limite"),
        branch("b", "qualquer outro caso"));

    RunDriver run = RunDriver.started(branched(manual, "a", "b"), rules);

    assertEquals(List.of("d"), run.refs());
    assertEquals(List.of(), evaluated);
  }

  private static void buildsTheMessageFromTheDataOfTheProcess() {
    Node ask = withFields(task("ask"),
        StepField.of("destino", "Destino", "text"));
    Node send = block("m", NodeKind.SEND_MESSAGE, EMAIL_SEND, "c-mail", "to",
        "etapas.ask.destino", "subject", "subject", "body", "body");
    RunLevel plan = planWithActivities(chain(ask, send));
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("subject", "Pedido").returning("body", "Chegou");

    RunDriver run = RunDriver.started(plan)
        .apply(complete("ask", Map.of("destino", "ana@example.com")));

    assertEquals(
        new ActivityInput(Map.of("to", "ana@example.com", "subject",
            "Pedido", "body", "Chegou"), List.of()),
        ActivityBlocks.inputOf(plan, run.state(), "m", expressions));
  }

  private static void keepsNoContentOfTheReceivedMessage() {
    RunDriver run = RunDriver.started(waitingForAMessage())
        .apply(complete("a"));

    run.apply(new RunEvent.MessageReceived("w", null));

    assertEquals(Map.of(), run.values("w"));
    assertEquals(List.of(),
        run.effect(RunEffect.StepResolved.class).entries());
  }
}
