package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.ContractGraphs.BALANCE;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.CONNECTION;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.HTTP_OPERATION;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.OUT_OF_STOCK_CODE;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.RESERVE;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.SOAP_CALL;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.reserving;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

/** A chamada que o plano da execução leva na etapa guiada por operação. */
class OperationCallTest {

  private static final String BLOCK = "b";
  private static final Declarations DECLARED = ContractGraphs.declarations();

  private static RunLevel planOf(Node node, Declarations declarations,
      Semantics semantics) {
    return RunLevel.of(around(node).withDeclarations(declarations),
        PublishedGraphs.none(), semantics, ContractGraphs.catalog());
  }

  private static RunStep stepOf(Node node, Declarations declarations) {
    return planOf(node, declarations, Semantics.CURRENT).step(BLOCK)
        .orElseThrow();
  }

  private static RunStep stepOf(Node node) {
    return stepOf(node, DECLARED);
  }

  private static Node calling(ActivityType activity, String operationRef) {
    return ContractGraphs.calling(BLOCK, NodeKind.AUTOMATED_TASK, activity,
        operationRef);
  }

  @Test
  void compilesTheHttpOperationWithTheConnectionOfTheBlock() {
    RunStep step = stepOf(reserving(BLOCK, "codigo", "\"P-1\"")
        .with(NodeField.CONNECTION_ID, "con-do-bloco"));
    HttpBinding binding = ContractGraphs.reserving();

    OperationCall call = step.call();

    assertEquals(RESERVE, call.ref());
    assertEquals(
        List.of(ContractGraphs.text("codigo", true),
            ContractGraphs.text("deposito", false),
            ContractGraphs.number("quantidade", true)),
        call.input());
    assertEquals(List.of("reserva", "validade"),
        call.output().stream().map(ItemField::name).toList());
    assertEquals(
        new OperationCall.Http(HttpBinding.Method.POST, binding.path(),
            "application/json", binding.input(), binding.output(),
            List.of(new OperationCall.HttpFault(409, OUT_OF_STOCK_CODE))),
        call.transport());
    assertEquals("con-do-bloco",
        step.node().data().text(NodeField.CONNECTION_ID));
    assertEquals(List.of("reserva", "validade"),
        step.fields().stream().map(StepField::key).toList());
  }

  @Test
  void compilesTheSoapOperationOfTheSameContract() {
    RunStep step = stepOf(calling(SOAP_CALL, BALANCE));
    SoapBinding binding = ContractGraphs.balance();

    assertEquals(BALANCE, step.call().ref());
    assertEquals(
        new OperationCall.Soap(SoapBinding.Version.V1_1, binding.action(),
            binding.input(), binding.output(),
            List.of(new OperationCall.SoapFault(
                ContractGraphs.element("ProdutoInexistente"),
                ContractGraphs.UNKNOWN_PRODUCT_CODE))),
        step.call().transport());
    assertEquals(CONNECTION,
        step.node().data().text(NodeField.CONNECTION_ID));
  }

  @Test
  void compilesASoapOperationThatDoesNotAnswer() {
    SoapBinding silent = new SoapBinding(SoapBinding.Version.V1_2, null,
        ContractGraphs.balance().input(), null, List.of());

    RunStep step = stepOf(calling(SOAP_CALL, BALANCE),
        ContractGraphs.declaring(silent));

    assertEquals(new OperationCall.Soap(SoapBinding.Version.V1_2, null,
        silent.input(), null, List.of()), step.call().transport());
  }

  @Test
  void sendsAMessageThroughTheOperationThatReceivesIt() {
    Node sending = ContractGraphs.calling(BLOCK, NodeKind.SEND_MESSAGE,
        HTTP_OPERATION, RESERVE).with(NodeField.MESSAGE_REF, "msg-reservar");

    assertEquals(RESERVE, stepOf(sending).call().ref());
  }

  @Test
  void theObjectsAndTheListsGoInTheCallWithTheirPlaces() {
    HttpBinding binding = ContractGraphs.http("/produtos/{codigo}",
        List.of(ContractGraphs.in("codigo", HttpBinding.Place.PATH, "codigo"),
            ContractGraphs.in("cliente", HttpBinding.Place.BODY, "customer")),
        List.of(ContractGraphs.out("itens", "lots")), List.of());
    Declarations structured = ContractGraphs.withReserveOutput(
        ContractGraphs.withReserveInput(ContractGraphs.declaring(binding),
            ContractGraphs.text("codigo", true), StructureGraphs.customer()),
        StructureGraphs.items());

    RunStep step = stepOf(reserving(BLOCK), structured);

    assertEquals(List.of(ContractGraphs.text("codigo", true),
        StructureGraphs.customer()), step.call().input());
    assertEquals(List.of(StructureGraphs.items()), step.call().output());
    assertEquals(
        new OperationCall.Http(HttpBinding.Method.POST, "/produtos/{codigo}",
            "application/json", binding.input(), binding.output(),
            List.of()),
        step.call().transport());
    assertEquals(List.of(), step.fields());
    assertEquals(List.of(StructureGraphs.items()), step.structuredResults());
  }

  @Test
  void thePlaceOfAFieldThatTheMessageDoesNotHaveStaysOut() {
    HttpBinding binding = ContractGraphs.reserving();
    Declarations smaller = ContractGraphs.withReserveOutput(
        ContractGraphs.withReserveInput(DECLARED,
            ContractGraphs.text("codigo", true)),
        ContractGraphs.text("reserva", true));

    OperationCall.Http http = (OperationCall.Http) stepOf(reserving(BLOCK),
        smaller).call().transport();

    assertEquals(List.of(binding.input().getFirst()), http.input());
    assertEquals(List.of(binding.output().getFirst()), http.output());
  }

  @Test
  void theSoapPartGoesInsideTheObjectOfTheMessage() {
    SoapBinding.Part name = ContractGraphs.part("cliente.nome", "Nome");
    SoapBinding binding = ContractGraphs.soap(
        List.of(name, ContractGraphs.part("cliente.idade", "Idade")),
        List.of());
    Declarations structured = ContractGraphs.withBalanceInput(
        ContractGraphs.declaring(binding), StructureGraphs.customer());

    OperationCall.Soap soap = (OperationCall.Soap) stepOf(
        calling(SOAP_CALL, BALANCE), structured).call().transport();

    assertEquals(List.of(name), soap.input().parts());
  }

  @Test
  void theSoapPartGoesInsideTheItemsOfTheList() {
    List<SoapBinding.Part> parts = List.of(
        ContractGraphs.part("itens", "Item"),
        ContractGraphs.part("itens.sku", "Sku"));
    SoapBinding binding = ContractGraphs.soap(
        List.of(parts.getFirst(), parts.getLast(),
            ContractGraphs.part("itens.lote", "Lote")),
        List.of());
    Declarations structured = ContractGraphs.withBalanceInput(
        ContractGraphs.declaring(binding), StructureGraphs.items());

    OperationCall.Soap soap = (OperationCall.Soap) stepOf(
        calling(SOAP_CALL, BALANCE), structured).call().transport();

    assertEquals(parts, soap.input().parts());
  }

  @Test
  void theFaultOfAnErrorWithoutACodeStaysOut() {
    Declarations uncoded = ContractGraphs.withErrors(DECLARED,
        ContractGraphs.error(ContractGraphs.OUT_OF_STOCK, "Sem saldo", null));

    OperationCall.Http http = (OperationCall.Http) stepOf(reserving(BLOCK),
        uncoded).call().transport();

    assertEquals(List.of(), http.faults());
  }

  @Test
  void onlyTheGuidedActivityWithABindingOfItsTransportHasACall() {
    Node unchosen = TestActivities.block(BLOCK, NodeKind.AUTOMATED_TASK,
        HTTP_OPERATION, CONNECTION);

    assertNull(stepOf(request(BLOCK)).call());
    assertNull(stepOf(request(BLOCK).with(NodeField.OPERATION_REF, RESERVE))
        .call());
    assertNull(stepOf(unchosen).call());
    assertNull(stepOf(calling(HTTP_OPERATION, BALANCE)).call());
    assertNull(stepOf(node(BLOCK, NodeKind.TASK)).call());
  }

  @Test
  void theSemanticsWithoutActivitiesHasNoCall() {
    RunStep step = planOf(reserving(BLOCK), DECLARED, Semantics.FIRST)
        .step(BLOCK).orElseThrow();

    assertNull(step.call());
  }

  @Test
  void theInnerCanvasReadsTheContractsOfTheProcess() {
    Node sub = node("p", NodeKind.SUBPROCESS).with(NodeField.PROCESS,
        around(reserving(BLOCK)));

    RunLevel inner = planOf(sub, DECLARED, Semantics.CURRENT).step("p")
        .orElseThrow().inner();

    assertEquals(RESERVE, inner.step(BLOCK).orElseThrow().call().ref());
  }

  @Test
  void theCopiesOfTheStepKeepTheCall() {
    RunStep step = stepOf(reserving(BLOCK));

    assertEquals(step.call(), step.withInnerLoops(List.of("x")).call());
    assertEquals(step.call(), step.closingCycle().call());
  }
}
