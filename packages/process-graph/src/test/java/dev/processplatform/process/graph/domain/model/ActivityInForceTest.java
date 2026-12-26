package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.ContractGraphs.BALANCE;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.HTTP_OPERATION;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.OUT_OF_STOCK_CODE;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.RESERVE;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.SOAP_CALL;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.reserving;
import static dev.processplatform.process.graph.domain.model.TestActivities.HTTP_REQUEST;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

class ActivityInForceTest {

  private static final Declarations DECLARED = ContractGraphs.declarations();

  private static Optional<ActivityType> of(Node node,
      Declarations declarations) {
    return ActivityInForce.of(node, declarations, ContractGraphs.catalog());
  }

  private static Node calling(ActivityType activity, String operationRef) {
    return ContractGraphs.calling("b", NodeKind.AUTOMATED_TASK, activity,
        operationRef);
  }

  private static List<String> namesOf(List<ItemField> fields) {
    return fields.stream().map(ItemField::name).toList();
  }

  @Test
  void theCommonActivityIsTheOneOfTheCatalog() {
    assertEquals(Optional.of(HTTP_REQUEST), of(request("b"), DECLARED));
    assertEquals(Optional.of(HTTP_REQUEST),
        of(request("b").with(NodeField.OPERATION_REF, RESERVE), DECLARED));
    assertEquals(Optional.empty(), ActivityInForce.of(request("b"), DECLARED,
        ActivityTypes.none()));
  }

  @Test
  void theGuidedActivityTakesTheFieldsAndTheErrorsOfItsOperation() {
    ActivityType found = of(reserving("b"), DECLARED).orElseThrow();

    assertEquals(HTTP_OPERATION.ref(), found.ref());
    assertEquals(HTTP_OPERATION.title(), found.title());
    assertEquals(HTTP_OPERATION.connectionType(), found.connectionType());
    assertTrue(found.guidedByOperation());
    assertEquals(List.of("codigo", "deposito", "quantidade"),
        namesOf(found.input()));
    assertEquals(List.of("reserva", "validade"), namesOf(found.output()));
    assertEquals(List.of("http_client_error", OUT_OF_STOCK_CODE),
        found.failureCodes());
  }

  @Test
  void theObjectsAndTheListsOfTheMessagesAreFieldsToo() {
    Declarations structured = ContractGraphs.withReserveOutput(
        ContractGraphs.withReserveInput(DECLARED,
            ContractGraphs.text("codigo", true), StructureGraphs.customer()),
        ContractGraphs.text("reserva", true), StructureGraphs.items());

    ActivityType found = of(reserving("b"), structured).orElseThrow();

    assertEquals(List.of(ContractGraphs.text("codigo", true),
        StructureGraphs.customer()), found.input());
    assertEquals(Optional.of(StructureGraphs.customer()),
        found.inputField("cliente"));
    assertEquals(List.of("reserva", "itens"), namesOf(found.output()));
    assertEquals(List.of("reserva"),
        found.resultFields().stream().map(StepField::key).toList());
  }

  @Test
  void theGuidedActivityWithoutAnOperationOfTheProcessHasNoShape() {
    Node unchosen = TestActivities.block("b", NodeKind.AUTOMATED_TASK,
        HTTP_OPERATION, "c");

    assertEquals(Optional.empty(), of(unchosen, DECLARED));
    assertEquals(Optional.empty(),
        of(calling(HTTP_OPERATION, "op-de-ninguem"), DECLARED));
    assertEquals(Optional.empty(),
        of(calling(HTTP_OPERATION, HTTP_OPERATION.ref().text()), DECLARED));
  }

  @Test
  void theOperationOfAnotherTransportKeepsTheFieldsWithoutItsErrors() {
    ActivityType found = of(calling(HTTP_OPERATION, BALANCE), DECLARED)
        .orElseThrow();

    assertEquals(List.of("codigo", "deposito"), namesOf(found.input()));
    assertEquals(HTTP_OPERATION.failureCodes(), found.failureCodes());
  }

  @Test
  void onlyTheActivityOfTheTransportCallsTheBinding() {
    OperationDeclaration reserve = DECLARED.operation(RESERVE).orElseThrow();
    OperationDeclaration byHand = ContractGraphs.reserveOperation(null);

    assertEquals(ContractGraphs.RESERVE_BINDING, ActivityInForce
        .bindingOf(reserve, DECLARED, HTTP_OPERATION).orElseThrow().id());
    assertEquals(Optional.empty(),
        ActivityInForce.bindingOf(reserve, DECLARED, SOAP_CALL));
    assertEquals(Optional.empty(),
        ActivityInForce.bindingOf(byHand, DECLARED, HTTP_OPERATION));
  }

  @Test
  void anErrorWithoutACodeIsNotAFailureOfTheActivity() {
    Declarations uncoded = ContractGraphs.withErrors(DECLARED,
        ContractGraphs.error(ContractGraphs.OUT_OF_STOCK, "Sem saldo", " "));

    assertEquals(HTTP_OPERATION.failureCodes(),
        of(reserving("b"), uncoded).orElseThrow().failureCodes());
  }
}
