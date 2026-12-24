package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.conformance.ConformanceFixtures.chain;
import static dev.processplatform.process.graph.conformance.ConformanceFixtures.planWithActivities;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestActivities.EMAIL_SEND;
import static dev.processplatform.process.graph.domain.model.TestActivities.block;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.ActivityBlocks;
import dev.processplatform.process.graph.domain.model.ActivityInput;
import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;

final class TaskCases {

  private TaskCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("07:07-091",
            "O envio conclui quando a atividade devolve o resultado",
            TaskCases::concludesTheSendWithTheActivityResult),
        new ConformanceCase("07:07-231",
            "Ao ativar, a tarefa de serviço espera a atividade com a entrada",
            TaskCases::waitsForTheActivityWithTheInputBuilt),
        new ConformanceCase("07:07-232",
            "A saída da atividade vira o dado da tarefa, que conclui",
            TaskCases::keepsTheOutputOfTheServiceAndConcludes),
        new ConformanceCase("07:07-234",
            "O envio ativa com a mensagem pronta, envia e conclui",
            TaskCases::sendsTheMessageAndConcludes),
        new ConformanceCase("08:08-199",
            "A tarefa humana conclui quando a pessoa entrega o trabalho",
            TaskCases::concludesTheHumanTaskWhenThePersonDelivers));
  }

  private static void concludesTheSendWithTheActivityResult() {
    RunDriver run = RunDriver.started(
        planWithActivities(chain(email("m"), task("after"))));
    assertEquals(RunStep.Waiting.ACTIVITY,
        run.effect(RunEffect.StepOpened.class).waiting());

    run.apply(sent("m"));

    assertEquals(List.of("after"), run.refs());
    assertEquals(RunEffect.ResolvedBy.ACTIVITY,
        run.effect(RunEffect.StepResolved.class).by());
  }

  private static void waitsForTheActivityWithTheInputBuilt() {
    RunLevel plan = planWithActivities(chain(request("r")));
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("\"POST\"", "POST")
        .returning("\"/pedidos\"", "/pedidos");

    RunDriver run = RunDriver.started(plan);

    assertEquals(RunStep.Waiting.ACTIVITY,
        run.effect(RunEffect.StepOpened.class).waiting());
    assertEquals(
        new ActivityInput(Map.of("method", "POST", "path", "/pedidos"),
            List.of()),
        ActivityBlocks.inputOf(plan, run.state(), "r", expressions));
  }

  private static void keepsTheOutputOfTheServiceAndConcludes() {
    RunDriver run = RunDriver.started(
        planWithActivities(chain(request("r"))));

    run.apply(new RunEvent.ActivityResult("r", null,
        Map.of("status", 201.0, "body", "{}")));

    assertEquals(Map.of("status", 201.0, "body", "{}"), run.values("r"));
    run.assertFinishedWith("Concluído");
  }

  private static void sendsTheMessageAndConcludes() {
    RunLevel plan = planWithActivities(chain(email("m")));
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("to", "ana@example.com")
        .returning("subject", "Pedido")
        .returning("body", "Chegou");
    RunDriver run = RunDriver.started(plan);
    assertEquals(
        new ActivityInput(Map.of("to", "ana@example.com", "subject",
            "Pedido", "body", "Chegou"), List.of()),
        ActivityBlocks.inputOf(plan, run.state(), "m", expressions));

    run.apply(sent("m"));

    run.assertFinishedWith("Concluído");
  }

  private static void concludesTheHumanTaskWhenThePersonDelivers() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.ASSIGNEE,
        new Assignee("role", "r-finance"));
    RunDriver run = RunDriver.started(chain(human, task("after")));

    run.apply(complete("h"));

    assertEquals(List.of("after"), run.refs());
    assertEquals(RunEffect.ResolvedBy.PERSON,
        run.effect(RunEffect.StepResolved.class).by());
  }

  private static Node email(String id) {
    return block(id, NodeKind.SEND_MESSAGE, EMAIL_SEND, "c-mail", "to", "to",
        "subject", "subject", "body", "body");
  }

  private static RunEvent sent(String step) {
    return new RunEvent.ActivityResult(step, null,
        Map.of("messageId", "msg-1"));
  }
}
