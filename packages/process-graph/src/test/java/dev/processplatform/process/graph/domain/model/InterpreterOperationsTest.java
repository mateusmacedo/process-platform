package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sending;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.LOOKUP;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.calling;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * A tarefa de envio com uma operação de serviço: a atividade leva a mensagem,
 * e a chave de correlação é preenchida como no envio pela plataforma.
 */
class InterpreterOperationsTest {

  private static final Node BY_SERVICE = calling("m", NodeKind.SEND_MESSAGE,
      LOOKUP, "numero", "n");

  private static RunLevel plan(Node... middle) {
    return RunLevel.of(
        sequence(middle).withDeclarations(OperationGraphs.declarations()),
        PublishedGraphs.none(), Semantics.CURRENT, OperationGraphs.catalog());
  }

  private static RunDriver started(Node... middle) {
    return RunDriver.started(plan(middle),
        new ScriptedExpressions().returning("n", 7));
  }

  private static boolean has(RunDriver run, Class<? extends RunEffect> type) {
    return run.effects().stream().anyMatch(type::isInstance);
  }

  @Test
  void theActivityLeadsTheMessageInsteadOfThePlatform() {
    RunDriver run = started(BY_SERVICE, receiving("r", "pago"));

    assertFalse(has(run, RunEffect.MessageSent.class));
    assertEquals(RunStep.Waiting.ACTIVITY,
        run.effect(RunEffect.StepOpened.class).waiting());
    assertEquals(OperationGraphs.ORDER_LOOKUP.resultFields(),
        run.plan().step("m").orElseThrow().formFields());
  }

  @Test
  void theMessageOfTheOperationFillsTheKeyBeforeTheActivityEnds() {
    RunDriver run = started(BY_SERVICE, receiving("r", "pago"));

    assertEquals(RunEffect.KeyOrigin.SENT,
        run.effect(RunEffect.CorrelationUpdated.class).origin());

    run.apply(new RunEvent.ActivityResult("m", null, Map.of("codigo", 7.0)));

    assertEquals(Map.of("prop-numero", 7.0),
        run.messageWaits().getFirst().keys().getFirst().values());
  }

  @Test
  void theMessageOfTheBlockIsAlsoLedByTheActivity() {
    Node both = BY_SERVICE.with(NodeField.MESSAGE_REF, "pedido");

    RunDriver run = started(both, receiving("r", "pago"));

    assertFalse(has(run, RunEffect.MessageSent.class));
    assertEquals(RunStep.Waiting.ACTIVITY,
        run.effect(RunEffect.StepOpened.class).waiting());
    assertEquals(RunEffect.KeyOrigin.SENT,
        run.effect(RunEffect.CorrelationUpdated.class).origin());
    assertEquals(new ActivityInput(Map.of("numero", 7.0), List.of()),
        ActivityBlocks.inputOf(run.plan(), run.state(), "m",
            new ScriptedExpressions().returning("n", 7)));
  }

  @Test
  void theOperationOfThePlatformPublishesAsWithoutAChoice() {
    Node chosen = sending("m", "pedido", "numero", "n").with(
        NodeField.OPERATION_REF, OperationRefs.ofMessage("pedido"));

    RunDriver run = started(chosen, receiving("r", "pago"));

    assertTrue(has(run, RunEffect.MessageSent.class));
    assertNull(run.plan().step("m").orElseThrow().resolution());
  }

  @Test
  void theOperationOfAnActivityChangesNothingInTheRun() {
    Node plain = TestActivities.request("a");
    Node chosen = plain.with(NodeField.OPERATION_REF, "http.request.v1");

    RunStep step = plan(chosen).step("a").orElseThrow();

    assertEquals(List.of(), step.messages());
    assertEquals(plan(plain).step("a").orElseThrow().resolution(),
        step.resolution());
  }
}
