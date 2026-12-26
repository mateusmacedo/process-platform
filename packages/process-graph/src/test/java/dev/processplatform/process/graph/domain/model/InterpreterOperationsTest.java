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

import java.util.Collections;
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

  /** A reserva que devolve o número, obrigatório, e os itens, também. */
  private static RunDriver reserving() {
    ListField items = StructureGraphs.items();
    Declarations declared = ContractGraphs.withReserveOutput(
        ContractGraphs.declarations(), ContractGraphs.text("reserva", true),
        new ListField(items.name(), items.title(), true, items.item()),
        StructureGraphs.customer());
    return RunDriver.started(RunLevel.of(
        TestGraphs.around(ContractGraphs.reserving("r"))
            .withDeclarations(declared),
        PublishedGraphs.none(), Semantics.CURRENT, ContractGraphs.catalog()));
  }

  private static RunEvent answered(Map<String, Object> values) {
    return new RunEvent.ActivityResult("r", null, values);
  }

  @Test
  void theAnswerOfTheOperationKeepsItsObjectsAndLists() {
    RunDriver run = reserving();

    run.apply(answered(Map.of("reserva", "R-1", "itens",
        List.of(StructureGraphs.itemOf("caixa-c", 3)), "cliente",
        StructureGraphs.customerOf("Ana", "Recife"), "outro", "x")));

    assertEquals(
        Map.of("reserva", "R-1", "itens",
            List.of(StructureGraphs.itemOf("caixa-c", 3.0)), "cliente",
            StructureGraphs.customerOf("Ana", "Recife")),
        run.values("r"));
    assertEquals(
        List.of("reserva=R-1", "Itens=Código: caixa-c, Quantidade: 3",
            "Cliente: Nome=Ana", "Cliente: Endereço: Cidade=Recife"),
        run.effect(RunEffect.StepResolved.class).entries().stream()
            .map(entry -> entry.label() + "=" + entry.text()).toList());
    run.assertFinishedWith("Concluído");
  }

  @Test
  void aLongListIsShortenedOnlyInTheTrail() {
    RunDriver run = reserving();
    List<Object> many = Collections.nCopies(100,
        StructureGraphs.itemOf("caixa-c", 3.0));

    run.apply(answered(Map.of("reserva", "R-1", "itens", many)));

    String shown = run.effect(RunEffect.StepResolved.class).entries()
        .getLast().text();
    assertEquals(501, shown.length());
    assertTrue(shown.endsWith("…"));
    assertEquals(many, run.values("r").get("itens"));
  }

  @Test
  void theAnswerThatDoesNotFitIsRefusedByThePathOfTheValue() {
    RunRefusal refusal = reserving().refuse(answered(Map.of("reserva", "R-1",
        "itens", List.of(StructureGraphs.itemOf("caixa-c", "três")))));

    assertEquals("invalid-fields", refusal.code());
    assertEquals("Corrija o valor dos campos: itens[0].quantidade.",
        refusal.message());
  }

  @Test
  void onlyTheActivityOwesTheObjectsAndListsOfTheAnswer() {
    RunDriver run = reserving();

    assertEquals("Preencha os campos obrigatórios: Itens.",
        run.refuse(answered(Map.of("reserva", "R-1"))).message());
    run.apply(RunDriver.complete("r", Map.of("reserva", "R-1")));

    assertEquals(Map.of("reserva", "R-1"), run.values("r"));
  }
}
