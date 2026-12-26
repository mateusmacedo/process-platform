package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.conformance.ConformanceFixtures.chain;
import static dev.processplatform.process.graph.conformance.ConformanceFixtures.planWithActivities;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.ScriptGraphs.result;
import static dev.processplatform.process.graph.domain.model.ScriptGraphs.script;
import static dev.processplatform.process.graph.domain.model.TestActivities.EMAIL_SEND;
import static dev.processplatform.process.graph.domain.model.TestActivities.block;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.ActivityBlocks;
import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.ActivityInput;
import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.ScriptGraphs;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

final class TaskCases {

  private TaskCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("07:07-091",
            "O envio conclui quando a atividade devolve o resultado",
            TaskCases::concludesTheSendWithTheActivityResult),
        new ConformanceCase("07:07-133",
            "O script roda na chegada, e a tarefa conclui quando ele termina",
            TaskCases::concludesWhenTheScriptEnds),
        new ConformanceCase("07:07-138",
            "Sem script, a tarefa conclui como a abstrata",
            TaskCases::concludesWithoutAScript),
        new ConformanceCase("07:07-231",
            "Ao ativar, a tarefa de serviço espera a atividade com a entrada",
            TaskCases::waitsForTheActivityWithTheInputBuilt),
        new ConformanceCase("07:07-232",
            "A saída da atividade vira o dado da tarefa, que conclui",
            TaskCases::keepsTheOutputOfTheServiceAndConcludes),
        new ConformanceCase("07:07-234",
            "O envio ativa com a mensagem pronta, envia e conclui",
            TaskCases::sendsTheMessageAndConcludes),
        new ConformanceCase("07:07-242",
            "O que o script devolve vira o dado da tarefa",
            TaskCases::keepsWhatTheScriptReturns),
        new ConformanceCase("08:08-199",
            "A tarefa humana conclui quando a pessoa entrega o trabalho",
            TaskCases::concludesTheHumanTaskWhenThePersonDelivers),
        new ConformanceCase("08:08-202",
            "O script que falha segue pela borda de erro da tarefa",
            TaskCases::followsTheErrorBoundaryWhenTheScriptFails),
        new ConformanceCase("09:09-103",
            "O script lê os dados do escopo da tarefa",
            TaskCases::readsTheDataOfTheScope));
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

  private static void concludesWhenTheScriptEnds() {
    RunDriver run = RunDriver.started(chain(script("s1"), task("after")),
        new ScriptedExpressions().returning(ScriptGraphs.SCRIPT, Map.of()));

    assertEquals(List.of("after"), run.refs());
    assertEquals(RunEffect.ResolvedBy.ENGINE,
        run.effect(RunEffect.StepResolved.class).by());
  }

  private static void concludesWithoutAScript() {
    RunDriver run = RunDriver
        .started(chain(ScriptGraphs.unwritten("s1"), task("after")));

    assertEquals(List.of("after"), run.refs());
    assertEquals(Map.of(), run.values("s1"));
  }

  private static void keepsWhatTheScriptReturns() {
    RunDriver run = RunDriver.started(
        chain(script("s1", result("total", ActivityField.Type.NUMBER))),
        new ScriptedExpressions().returning(ScriptGraphs.SCRIPT,
            Map.of("total", 4500.0)));

    assertEquals(Map.of("total", 4500.0), run.values("s1"));
    run.assertFinishedWith("Concluído");
  }

  private static void followsTheErrorBoundaryWhenTheScriptFails() {
    RunDriver run = RunDriver.started(
        ErrorGraphs.guarded(script("s1"),
            ErrorGraphs.catching("x", "s1", null)),
        new ScriptedExpressions().failing(ScriptGraphs.SCRIPT,
            "A expressão divide por zero."));

    assertEquals(List.of("r-x"), run.refs());
    assertEquals("script_error",
        run.effect(RunEffect.ErrorCaught.class).errorCode());
  }

  private static void readsTheDataOfTheScope() {
    Node order = node("pedido", NodeKind.HUMAN_TASK).with(NodeField.FIELDS,
        List.of(result("valor", ActivityField.Type.NUMBER)));
    RunDriver run = RunDriver.started(
        chain(order,
            script("s1", result("dobro", ActivityField.Type.NUMBER))),
        new ScriptedExpressions().computing(ScriptGraphs.SCRIPT,
            scope -> new ExpressionEngine.Evaluated(Map.of("dobro",
                2 * (Double) scope.steps().get("pedido").get("valor")))));

    run.apply(complete("pedido", Map.of("valor", 50.0)));

    assertEquals(Map.of("dobro", 100.0), run.values("s1"));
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
