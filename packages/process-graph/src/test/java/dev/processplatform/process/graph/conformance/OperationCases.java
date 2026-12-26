package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.LOOKUP;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.calling;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.ActivityBlocks;
import dev.processplatform.process.graph.domain.model.ActivityInput;
import dev.processplatform.process.graph.domain.model.ContractGraphs;
import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.OperationGraphs;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunMessageWait;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.model.Semantics;

/**
 * As tarefas que chamam a operação de uma interface do processo (BPMN 2.0,
 * 10.2.3.1 e 13.2.3).
 */
final class OperationCases {

  private static final Map<String, Object> PAID = Map.of("codigo", 7.0);

  private OperationCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("07:07-091",
            "O envio por uma operação conclui quando o serviço responde",
            OperationCases::concludesTheSendWithTheAnswerOfTheOperation),
        new ConformanceCase("07:07-231",
            "Ao ativar, a operação é chamada com os dados da mensagem de "
                + "entrada",
            OperationCases::invokesTheOperationWithTheInputMessage),
        new ConformanceCase("07:07-232",
            "Os dados da mensagem de saída da operação viram o dado da tarefa",
            OperationCases::keepsTheOutputMessageOfTheOperation),
        new ConformanceCase("08:08-192",
            "A tarefa de serviço espera a operação e conclui com a resposta",
            OperationCases::keepsTheOutputMessageOfTheOperation),
        new ConformanceCase("08:08-193",
            "O fault declarado na operação interrompe a tarefa e segue pela "
                + "borda",
            OperationCases::interruptsWithTheFaultOfTheOperation),
        new ConformanceCase("07:07-231",
            "Ao ativar, a operação importada é chamada pelo vínculo do "
                + "contrato, com os dados da mensagem de entrada",
            OperationCases::invokesTheImportedOperationThroughItsBinding),
        new ConformanceCase("07:07-232",
            "Os dados da mensagem de saída da operação importada viram o dado "
                + "da tarefa",
            OperationCases::keepsTheOutputMessageOfTheImportedOperation),
        new ConformanceCase("08:08-193",
            "O fault da operação importada interrompe a tarefa e segue pela "
                + "borda",
            OperationCases::interruptsWithTheFaultOfTheImportedOperation));
  }

  private static RunLevel plan(Node... middle) {
    return RunLevel.of(
        sequence(middle).withDeclarations(OperationGraphs.declarations()),
        PublishedGraphs.none(), Semantics.CURRENT, OperationGraphs.catalog());
  }

  private static ScriptedExpressions numbered() {
    return new ScriptedExpressions().returning("n", 7);
  }

  private static void concludesTheSendWithTheAnswerOfTheOperation() {
    RunDriver run = RunDriver.started(
        plan(calling("m", NodeKind.SEND_MESSAGE, LOOKUP, "numero", "n"),
            receiving("r", "pago")),
        numbered());

    run.apply(new RunEvent.ActivityResult("m", null, PAID));

    assertEquals(RunEffect.ResolvedBy.ACTIVITY,
        run.effect(RunEffect.StepResolved.class).by());
    assertEquals(List.of("r"),
        run.messageWaits().stream().map(RunMessageWait::step).toList());
  }

  private static void invokesTheOperationWithTheInputMessage() {
    RunLevel plan = plan(
        calling("a", NodeKind.AUTOMATED_TASK, LOOKUP, "numero", "n"));

    RunDriver run = RunDriver.started(plan, numbered());

    assertEquals(RunStep.Waiting.ACTIVITY,
        run.effect(RunEffect.StepOpened.class).waiting());
    assertEquals(new ActivityInput(Map.of("numero", 7.0), List.of()),
        ActivityBlocks.inputOf(plan, run.state(), "a", numbered()));
  }

  private static void interruptsWithTheFaultOfTheOperation() {
    Graph drawn = ErrorGraphs
        .guarded(calling("a", NodeKind.AUTOMATED_TASK, LOOKUP, "numero", "n"),
            ErrorGraphs.catching("b", "a", "sem-pedido"))
        .withDeclarations(OperationGraphs.declarations());
    RunDriver run = RunDriver.started(
        RunLevel.of(drawn, PublishedGraphs.none(), Semantics.CURRENT,
            OperationGraphs.catalog()),
        numbered());

    run.apply(new RunEvent.ActivityFailed("a", null, "order_not_found",
        Map.of()));

    assertEquals("order_not_found",
        run.effect(RunEffect.ErrorCaught.class).errorCode());
    assertEquals(List.of("r-b"), run.refs());
  }

  private static void keepsTheOutputMessageOfTheOperation() {
    RunDriver run = RunDriver.started(
        plan(calling("a", NodeKind.AUTOMATED_TASK, LOOKUP, "numero", "n")),
        numbered());

    run.apply(new RunEvent.ActivityResult("a", null, PAID));

    assertEquals(PAID, run.values("a"));
    run.assertFinishedWith("Concluído");
  }

  private static RunLevel importedPlan(Graph drawn) {
    return RunLevel.of(
        drawn.withDeclarations(ContractGraphs.declarations()),
        PublishedGraphs.none(), Semantics.CURRENT, ContractGraphs.catalog());
  }

  private static Node reserving() {
    return ContractGraphs.reserving("a", "codigo", "produto", "quantidade",
        "n");
  }

  private static ScriptedExpressions ordered() {
    return numbered().returning("produto", "P-1");
  }

  private static void invokesTheImportedOperationThroughItsBinding() {
    RunLevel plan = importedPlan(sequence(reserving()));

    RunDriver run = RunDriver.started(plan, ordered());

    assertEquals(RunStep.Waiting.ACTIVITY,
        run.effect(RunEffect.StepOpened.class).waiting());
    assertEquals(ContractGraphs.RESERVE,
        plan.step("a").orElseThrow().call().ref());
    assertEquals(
        new ActivityInput(Map.of("codigo", "P-1", "quantidade", 7.0),
            List.of()),
        ActivityBlocks.inputOf(plan, run.state(), "a", ordered()));
  }

  private static void keepsTheOutputMessageOfTheImportedOperation() {
    Map<String, Object> reserved = Map.of("reserva", "R-1", "validade",
        "2026-12-31");
    RunDriver run = RunDriver.started(importedPlan(sequence(reserving())),
        ordered());

    run.apply(new RunEvent.ActivityResult("a", null, reserved));

    assertEquals(reserved, run.values("a"));
    run.assertFinishedWith("Concluído");
  }

  private static void interruptsWithTheFaultOfTheImportedOperation() {
    Graph drawn = ErrorGraphs.guarded(reserving(),
        ErrorGraphs.catching("b", "a", ContractGraphs.OUT_OF_STOCK));
    RunDriver run = RunDriver.started(importedPlan(drawn), ordered());

    run.apply(new RunEvent.ActivityFailed("a", null,
        ContractGraphs.OUT_OF_STOCK_CODE, Map.of()));

    assertEquals(ContractGraphs.OUT_OF_STOCK_CODE,
        run.effect(RunEffect.ErrorCaught.class).errorCode());
    assertEquals(List.of("r-b"), run.refs());
  }
}
